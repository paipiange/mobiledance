package com.paipiange.dancecore.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class Vec2Test {

    @Test
    fun arithmetic() {
        val a = Vec2(1f, 2f)
        val b = Vec2(3f, 4f)
        assertEquals(Vec2(4f, 6f), a + b)
        assertEquals(Vec2(-2f, -2f), a - b)
        assertEquals(Vec2(2f, 4f), a * 2f)
        assertEquals(Vec2(0.5f, 1f), a / 2f)
    }

    @Test
    fun lerp_midpoint() {
        val m = Vec2(0f, 0f).lerp(Vec2(10f, 20f), 0.5f)
        assertEquals(5f, m.x, 1e-6f)
        assertEquals(10f, m.y, 1e-6f)
    }

    @Test
    fun lengthAndDistance() {
        assertEquals(5f, Vec2(3f, 4f).length(), 1e-6f)
        assertEquals(5f, Vec2(1f, 1f).distance(Vec2(4f, 5f)), 1e-6f)
    }

    @Test
    fun finiteCheck() {
        assertTrue(Vec2(1f, 2f).isFinite())
        assertFalse(Vec2(Float.NaN, 0f).isFinite())
        assertFalse(Vec2(0f, Float.POSITIVE_INFINITY).isFinite())
    }
}
