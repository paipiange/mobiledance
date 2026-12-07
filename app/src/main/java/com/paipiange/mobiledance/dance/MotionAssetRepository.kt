package com.paipiange.mobiledance.dance

import android.content.Context
import android.util.Log
import com.paipiange.dancecore.model.MotionClip
import com.paipiange.dancecore.motion.MotionParseException
import com.paipiange.dancecore.motion.MotionParser
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 动作目录条目（motions/index.json）。 */
@Serializable
data class MotionCatalogEntry(
    val id: String,
    val name: String,
    @SerialName("name_en") val nameEn: String = "",
    val hasBall: Boolean = false,
    val durationSec: Float = 0f
)

@Serializable
private data class MotionCatalogDto(
    val schemaVersion: Int = 1,
    val entries: List<MotionCatalogEntry> = emptyList()
)

/**
 * 内置动作素材加载：assets/motions/<id>.json。
 * 严格大小上限（10 MiB）；请求素材损坏/缺失时回退原创篮球动作（D09），
 * 篮球也失败才返回 null（调用方拒绝开始，不崩溃）。
 */
class MotionAssetRepository(context: Context) {

    companion object {
        private const val TAG = "MotionAssetRepo"
        const val MAX_CHARS = 10 * 1024 * 1024
        const val FALLBACK_ID = "basketball"
        private val ID_PATTERN = Regex("[a-z0-9_]+")
    }

    private val assets = context.assets
    private val cache = HashMap<String, MotionClip?>()
    private var cachedCatalog: List<MotionCatalogEntry>? = null

    /** 全部内置动作目录（设置页选择、自动连播顺序）。读取失败返回空列表。 */
    fun catalog(): List<MotionCatalogEntry> {
        cachedCatalog?.let { return it }
        val list = try {
            val text = assets.open("motions/index.json").bufferedReader().use { it.readText() }
            Json { ignoreUnknownKeys = true }
                .decodeFromString(MotionCatalogDto.serializer(), text).entries
        } catch (e: Exception) {
            Log.w(TAG, "motions/index.json 读取失败", e)
            emptyList()
        }
        cachedCatalog = list
        return list
    }

    fun load(motionId: String): MotionClip? {
        cache[motionId]?.let { return it }
        val ids = if (motionId == FALLBACK_ID) listOf(motionId)
        else listOf(motionId, FALLBACK_ID)
        for (id in ids) {
            val clip = tryLoad(id)
            cache[id] = clip
            if (clip != null) return clip
        }
        return null
    }

    private fun tryLoad(id: String): MotionClip? {
        if (!ID_PATTERN.matches(id)) return null
        val path = "motions/$id.json"
        return try {
            val text = assets.open(path).bufferedReader().use { it.readText() }
            if (text.length > MAX_CHARS) {
                Log.w(TAG, "$path 超过 10 MiB 上限，拒绝加载")
                return null
            }
            MotionParser.parse(text)
        } catch (e: MotionParseException) {
            Log.w(TAG, "$path 解析失败：${e.message}")
            null
        } catch (e: Exception) {
            Log.w(TAG, "$path 读取失败", e)
            null
        }
    }
}
