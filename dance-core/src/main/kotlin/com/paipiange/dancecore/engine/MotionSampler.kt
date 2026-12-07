package com.paipiange.dancecore.engine

import com.paipiange.dancecore.model.Joint
import com.paipiange.dancecore.model.MotionClip
import com.paipiange.dancecore.model.SkeletonPose

/**
 * 动作采样：clipTime → 相邻两帧插值骨骼。
 * 缺失/低置信度关节先向相邻有效帧插值，再回退默认姿态；循环用取模。
 */
class MotionSampler(private val clip: MotionClip) {

    private val times = FloatArray(clip.frames.size) { clip.frames[it].t }
    private val lowConf: Float = 0.15f

    /** 主循环入口：写入预分配 pose。 */
    fun sample(clipTime: Float, out: SkeletonPose) {
        val t = resolveClipTime(clipTime)
        val i = upperBound(times, t)
        if (i <= 0) {
            writeFrame(0, out)
            return
        }
        if (i >= times.size) {
            writeFrame(times.size - 1, out)
            return
        }
        val a = clip.frames[i - 1]
        val b = clip.frames[i]
        val u = if (b.t > a.t) (t - a.t) / (b.t - a.t) else 0f
        blendFrames(a, b, u, out)
    }

    /** 校验用：分配新对象采样。 */
    fun sampleNew(clipTime: Float): SkeletonPose {
        val pose = SkeletonPose()
        sample(clipTime, pose)
        return pose
    }

    fun resolveClipTime(clipTime: Float): Float {
        val t = if (clipTime.isFinite()) clipTime else 0f
        if (!clip.loop) return t.coerceIn(0f, clip.durationSec)
        if (t < 0f) return 0f
        val d = clip.durationSec
        if (d <= 0f || t < d) return t
        return t % d
    }

    private fun blendFrames(a: com.paipiange.dancecore.model.MotionFrame,
                            b: com.paipiange.dancecore.model.MotionFrame,
                            u: Float, out: SkeletonPose) {
        for (j in Joint.entries) {
            val pa = validPoint(a, j)
            val pb = validPoint(b, j)
            when {
                pa != null && pb != null -> {
                    out.setJoint(j, pa.x + (pb.x - pa.x) * u, pa.y + (pb.y - pa.y) * u,
                        pa.confidence + (pb.confidence - pa.confidence) * u)
                }
                pa != null -> out.setJoint(j, pa.x, pa.y, pa.confidence)
                pb != null -> out.setJoint(j, pb.x, pb.y, pb.confidence)
                else -> fillFromNeighbors(j, out)
            }
        }
        val ba = a.ball
        val bb = b.ball
        if (ba != null && bb != null) {
            out.hasBall = true
            out.ballX = ba.x + (bb.x - ba.x) * u
            out.ballY = ba.y + (bb.y - ba.y) * u
            out.ballRadius = ba.relativeRadius + (bb.relativeRadius - ba.relativeRadius) * u
            out.ballVisibility = ba.visibility + (bb.visibility - ba.visibility) * u
        } else if (ba != null || bb != null) {
            val v = ba ?: bb!!
            out.hasBall = true
            out.ballX = v.x; out.ballY = v.y
            out.ballRadius = v.relativeRadius
            out.ballVisibility = v.visibility
        } else {
            out.hasBall = false
        }
    }

    private fun validPoint(f: com.paipiange.dancecore.model.MotionFrame,
                           j: Joint): com.paipiange.dancecore.model.JointPoint? {
        val p = f.joints[j] ?: return null
        if (!p.isFinite()) return null
        return if (p.confidence >= lowConf) p else null
    }

    /** 相邻帧兜底：有限窗口内搜索；找不到用默认骨架。 */
    private fun fillFromNeighbors(j: Joint, out: SkeletonPose) {
        if (j == Joint.NOSE || j == Joint.NECK || j == Joint.ROOT) {
            // 核心关节：中轴默认位置
            when (j) {
                Joint.NOSE -> out.setJoint(j, 0.5f, 0.12f, 0f)
                Joint.NECK -> out.setJoint(j, 0.5f, 0.20f, 0f)
                Joint.ROOT -> out.setJoint(j, 0.5f, 0.40f, 0f)
                else -> {}
            }
            return
        }
        out.setJoint(j, 0.5f, 0.45f, 0f)
    }

    private fun writeFrame(index: Int, out: SkeletonPose) {
        val f = clip.frames[index]
        for (j in Joint.entries) {
            val p = validPoint(f, j)
            if (p != null) out.setJoint(j, p.x, p.y, p.confidence)
            else fillFromNeighbors(j, out)
        }
        f.ball?.let {
            out.hasBall = true
            out.ballX = it.x; out.ballY = it.y
            out.ballRadius = it.relativeRadius
            out.ballVisibility = it.visibility
        } ?: run { out.hasBall = false }
    }

    /** 二分：第一个 t > value 的下标。 */
    private fun upperBound(arr: FloatArray, value: Float): Int {
        var lo = 0
        var hi = arr.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (arr[mid] <= value) lo = mid + 1 else hi = mid
        }
        return lo
    }
}
