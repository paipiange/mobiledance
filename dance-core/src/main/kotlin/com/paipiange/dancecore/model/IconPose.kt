package com.paipiange.dancecore.model

/**
 * 每帧输出给渲染层的图标姿态（预分配数组由 PoseBuffer 承载，
 * 这里仅作为语义类型说明与测试用途）。
 */
data class IconPose(
    val cx: Float,
    val cy: Float,
    val rotationDeg: Float,
    val scale: Float,
    val alpha: Float
)

/** 预分配姿态缓冲：容量 = 参与图标数。 */
class PoseBuffer(val capacity: Int) {
    val cx = FloatArray(capacity)
    val cy = FloatArray(capacity)
    val rotationDeg = FloatArray(capacity)
    val scale = FloatArray(capacity)
    val alpha = FloatArray(capacity)

    init {
        for (i in 0 until capacity) alpha[i] = 1f
    }

    fun set(i: Int, pose: IconPose) {
        cx[i] = pose.cx
        cy[i] = pose.cy
        rotationDeg[i] = pose.rotationDeg
        scale[i] = pose.scale
        alpha[i] = pose.alpha
    }

    fun get(i: Int): IconPose = IconPose(cx[i], cy[i], rotationDeg[i], scale[i], alpha[i])

    fun lerpInto(from: PoseBuffer, to: PoseBuffer, u: Float) {
        for (i in 0 until capacity) {
            cx[i] = from.cx[i] + (to.cx[i] - from.cx[i]) * u
            cy[i] = from.cy[i] + (to.cy[i] - from.cy[i]) * u
            rotationDeg[i] = from.rotationDeg[i] +
                shortestAngleDelta(from.rotationDeg[i], to.rotationDeg[i]) * u
            scale[i] = from.scale[i] + (to.scale[i] - from.scale[i]) * u
            alpha[i] = from.alpha[i] + (to.alpha[i] - from.alpha[i]) * u
        }
    }

    fun copyFrom(o: PoseBuffer) {
        System.arraycopy(o.cx, 0, cx, 0, capacity)
        System.arraycopy(o.cy, 0, cy, 0, capacity)
        System.arraycopy(o.rotationDeg, 0, rotationDeg, 0, capacity)
        System.arraycopy(o.scale, 0, scale, 0, capacity)
        System.arraycopy(o.alpha, 0, alpha, 0, capacity)
    }

    companion object {
        fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
            var d = (toDeg - fromDeg) % 360f
            if (d > 180f) d -= 360f
            if (d < -180f) d += 360f
            return d
        }
    }
}
