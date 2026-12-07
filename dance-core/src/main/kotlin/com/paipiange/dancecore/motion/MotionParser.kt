package com.paipiange.dancecore.motion

import com.paipiange.dancecore.model.BallState
import com.paipiange.dancecore.model.Joint
import com.paipiange.dancecore.model.JointPoint
import com.paipiange.dancecore.model.MotionClip
import com.paipiange.dancecore.model.MotionFrame
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 动作解析失败（含原因），调用方按用户可读信息提示。 */
class MotionParseException(message: String) : Exception(message)

/**
 * 内部标准动作 JSON 解析器，严格校验：
 * schema 版本、数值 finite、时间严格递增、首帧 t=0、末帧不超过声明时长、
 * 至少 2 帧、帧数/时长上限、球字段格式。
 */
object MotionParser {

    const val MAX_FRAMES = 12000
    const val MAX_DURATION_SEC = 300f

    private val json = Json { ignoreUnknownKeys = true; isLenient = false }

    @Serializable
    data class FrameDto(
        val t: Float,
        val joints: Map<String, List<Float>> = emptyMap(),
        val ball: List<Float>? = null
    )

    @Serializable
    data class MotionFileDto(
        val schemaVersion: Int,
        val id: String,
        val name: String,
        @SerialName("name_en") val nameEn: String = "",
        val durationSec: Float,
        val coordinateSystem: String = "top_left_normalized",
        val referenceBpm: Int = 120,
        val loop: Boolean = true,
        val hasBall: Boolean = false,
        val frames: List<FrameDto>
    )

    /** 解析文本；bottom-left 坐标系自动翻转为 top-left。 */
    fun parse(text: String): MotionClip {
        val dto = try {
            json.decodeFromString(MotionFileDto.serializer(), text)
        } catch (e: Exception) {
            throw MotionParseException("JSON 解析失败：${e.message}")
        }
        if (dto.schemaVersion != 1) throw MotionParseException("不支持的 schema 版本 ${dto.schemaVersion}")
        if (dto.id.isBlank()) throw MotionParseException("id 为空")
        if (dto.name.isBlank()) throw MotionParseException("name 为空")
        if (!dto.durationSec.isFinite() || dto.durationSec <= 0f || dto.durationSec > MAX_DURATION_SEC) {
            throw MotionParseException("durationSec 非法：${dto.durationSec}")
        }
        if (dto.frames.size < 2) throw MotionParseException("帧数不足（至少 2 帧）")
        if (dto.frames.size > MAX_FRAMES) throw MotionParseException("帧数超过上限 $MAX_FRAMES")
        if (dto.referenceBpm !in 30..300) throw MotionParseException("referenceBpm 非法")
        val flipY = when (dto.coordinateSystem) {
            "top_left_normalized" -> false
            "bottom_left_normalized" -> true
            else -> throw MotionParseException("未知坐标系 ${dto.coordinateSystem}")
        }
        var prevT = -1f
        val frames = ArrayList<MotionFrame>(dto.frames.size)
        for ((index, f) in dto.frames.withIndex()) {
            if (!f.t.isFinite()) throw MotionParseException("第 $index 帧时间非有限值")
            if (index == 0) {
                if (f.t != 0f) throw MotionParseException("首帧 t 必须为 0")
            } else if (f.t <= prevT) {
                throw MotionParseException("第 $index 帧时间未严格递增（t=${f.t}，prev=$prevT）")
            }
            prevT = f.t
            if (f.t > dto.durationSec + 1e-3f) {
                throw MotionParseException("第 $index 帧时间 ${f.t} 超过声明时长 ${dto.durationSec}")
            }
            val joints = HashMap<Joint, JointPoint>()
            for ((key, values) in f.joints) {
                val joint = Joint.fromKey(key) ?: throw MotionParseException("未知关节名 $key")
                if (values.size !in 2..3) throw MotionParseException("关节 $key 值个数非法")
                val x = values[0]
                val y = values[1]
                val conf = if (values.size == 3) values[2] else 1f
                if (!x.isFinite() || !y.isFinite() || !conf.isFinite()) {
                    throw MotionParseException("关节 $key 含非有限值")
                }
                if (conf < 0f || conf > 1f) throw MotionParseException("关节 $key 置信度非法")
                if (x < -0.2f || x > 1.2f || y < -0.2f || y > 1.2f) {
                    throw MotionParseException("关节 $key 坐标越界（${x},${y}）")
                }
                joints[joint] = JointPoint(x, if (flipY) 1f - y else y, conf)
            }
            var ball: BallState? = null
            f.ball?.let { b ->
                if (b.size != 4) throw MotionParseException("第 $index 帧球字段必须为 4 个数值")
                if (b.any { !it.isFinite() }) throw MotionParseException("第 $index 帧球含非有限值")
                ball = BallState(b[0], if (flipY) 1f - b[1] else b[1], b[2], b[3])
                if (ball.relativeRadius <= 0f || ball.relativeRadius > 0.5f) {
                    throw MotionParseException("球半径非法 ${ball.relativeRadius}")
                }
                if (ball.visibility < 0f || ball.visibility > 1f) {
                    throw MotionParseException("球可见度非法 ${ball.visibility}")
                }
            }
            if (dto.hasBall && ball == null) {
                throw MotionParseException("hasBall=true 但第 $index 帧缺少球轨迹")
            }
            if (index == 0) {
                val missing = Joint.REQUIRED.filter { it !in joints }
                if (missing.isNotEmpty()) {
                    throw MotionParseException("首帧缺少必需关节：${missing.joinToString { it.key }}")
                }
            }
            frames.add(MotionFrame(f.t, joints, ball))
        }
        return MotionClip(
            id = dto.id,
            name = dto.name,
            nameEn = dto.nameEn,
            durationSec = dto.durationSec,
            referenceBpm = dto.referenceBpm,
            loop = dto.loop,
            hasBall = dto.hasBall,
            frames = frames
        )
    }
}
