package com.paipiange.dancecore.model

import com.paipiange.dancecore.math.Bounds

/** 单关节位置与置信度。 */
data class JointPoint(val x: Float, val y: Float, val confidence: Float) {
    fun isFinite(): Boolean = x.isFinite() && y.isFinite() && confidence.isFinite()
}

/** 篮球轨迹：[x, y, relativeRadius, visibility]。 */
data class BallState(
    val x: Float,
    val y: Float,
    val relativeRadius: Float,
    val visibility: Float
)

/** 关键帧：时间 + 关节集合 + 可选球。 */
data class MotionFrame(
    val t: Float,
    val joints: Map<Joint, JointPoint>,
    val ball: BallState? = null
)

/** 解析并校验通过的动作剪辑。 */
data class MotionClip(
    val id: String,
    val name: String,
    val nameEn: String = "",
    val durationSec: Float,
    val referenceBpm: Int,
    val loop: Boolean,
    val hasBall: Boolean,
    val frames: List<MotionFrame>
) {
    /** 整个动作的稳定包围盒（含球），供舞台统一缩放。 */
    val bounds: Bounds by lazy {
        var b = Bounds.EMPTY
        for (f in frames) {
            for ((_, jp) in f.joints) {
                if (!jp.isFinite()) continue
                b = b.union(Bounds(jp.x, jp.y, jp.x, jp.y))
            }
            f.ball?.let { ball ->
                b = b.union(Bounds(ball.x - ball.relativeRadius, ball.y - ball.relativeRadius,
                    ball.x + ball.relativeRadius, ball.y + ball.relativeRadius))
            }
        }
        b
    }
}
