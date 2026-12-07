package com.paipiange.dancecore.math

import kotlin.math.max
import kotlin.math.min

/** 轴对齐包围盒，用于动作稳定包围盒与舞台映射。 */
data class Bounds(val minX: Float, val minY: Float, val maxX: Float, val maxY: Float) {

    val width: Float get() = maxX - minX
    val height: Float get() = maxY - minY
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f

    fun union(o: Bounds): Bounds = Bounds(
        min(minX, o.minX), min(minY, o.minY),
        max(maxX, o.maxX), max(maxY, o.maxY)
    )

    fun expanded(margin: Float): Bounds = Bounds(
        minX - margin, minY - margin, maxX + margin, maxY + margin
    )

    fun contains(p: Vec2): Boolean =
        p.x in minX..maxX && p.y in minY..maxY

    fun isValid(): Boolean = width >= 0f && height >= 0f &&
        minX.isFinite() && minY.isFinite() && maxX.isFinite() && maxY.isFinite()

    companion object {
        val EMPTY = Bounds(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)

        fun fromPoints(points: Iterable<Vec2>): Bounds {
            var b = EMPTY
            for (p in points) {
                b = Bounds(min(b.minX, p.x), min(b.minY, p.y),
                    max(b.maxX, p.x), max(b.maxY, p.y))
            }
            return b
        }
    }
}
