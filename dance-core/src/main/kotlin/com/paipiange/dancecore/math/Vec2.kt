package com.paipiange.dancecore.math

import kotlin.math.sqrt

/** 二维向量，编舞核心的坐标基础类型。 */
data class Vec2(val x: Float, val y: Float) {

    operator fun plus(o: Vec2): Vec2 = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2): Vec2 = Vec2(x - o.x, y - o.y)
    operator fun times(s: Float): Vec2 = Vec2(x * s, y * s)
    operator fun div(s: Float): Vec2 = Vec2(x / s, y / s)

    fun lerp(o: Vec2, u: Float): Vec2 = Vec2(x + (o.x - x) * u, y + (o.y - y) * u)

    fun length(): Float = sqrt(x * x + y * y)

    fun distance(o: Vec2): Float = (this - o).length()

    fun isFinite(): Boolean = x.isFinite() && y.isFinite()

    companion object {
        val ZERO = Vec2(0f, 0f)
    }
}
