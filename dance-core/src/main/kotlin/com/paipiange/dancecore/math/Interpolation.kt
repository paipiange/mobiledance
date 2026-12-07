package com.paipiange.dancecore.math

import kotlin.math.abs
import kotlin.math.min

object Interpolation {

    fun clamp01(v: Float): Float = when {
        v <= 0f -> 0f
        v >= 1f -> 1f
        else -> v
    }

    fun lerp(a: Float, b: Float, u: Float): Float = a + (b - a) * clamp01(u)

    /** smoothstep 缓动，用于聚合/复位动画。 */
    fun smoothstep(t: Float): Float {
        val x = clamp01(t)
        return x * x * (3f - 2f * x)
    }

    /** 角度最短路径插值（度）。 */
    fun lerpAngleShortest(aDeg: Float, bDeg: Float, u: Float): Float {
        var diff = (bDeg - aDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return aDeg + diff * clamp01(u)
    }

    /** 限制角度到 [-limit, limit]（度），保持符号。 */
    fun clampAngle(vDeg: Float, limitDeg: Float): Float {
        val lim = abs(limitDeg)
        return vDeg.coerceIn(-lim, lim)
    }

    /** 限制变化率：单步最多移动 maxStep，用于过大的 dt 防抖。 */
    fun stepTowards(current: Float, target: Float, maxStep: Float): Float {
        val d = target - current
        if (abs(d) <= maxStep) return target
        return current + (if (d > 0) maxStep else -maxStep)
    }

    /** 取两数中更接近 t 的插值权重（0..1），供二分查找使用。 */
    fun fraction(a: Float, b: Float, t: Float): Float {
        val span = b - a
        if (abs(span) < 1e-6f) return 0f
        return clamp01((t - a) / span)
    }
}
