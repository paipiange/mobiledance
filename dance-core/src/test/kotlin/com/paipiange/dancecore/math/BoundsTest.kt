package com.paipiange.dancecore.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundsTest {

    @Test
    fun fromPoints() {
        val b = Bounds.fromPoints(listOf(Vec2(0f, 1f), Vec2(2f, 3f), Vec2(-1f, 0.5f)))
        assertEquals(-1f, b.minX, 1e-6f)
        assertEquals(0.5f, b.minY, 1e-6f)
        assertEquals(2f, b.maxX, 1e-6f)
        assertEquals(3f, b.maxY, 1e-6f)
        assertEquals(3f, b.width, 1e-6f)
        assertEquals(2.5f, b.height, 1e-6f)
    }

    @Test
    fun unionAndExpand() {
        val a = Bounds(0f, 0f, 1f, 1f)
        val b = Bounds(0.5f, 0.5f, 2f, 2f)
        val u = a.union(b)
        assertEquals(Bounds(0f, 0f, 2f, 2f), u)
        val e = a.expanded(0.5f)
        assertEquals(Bounds(-0.5f, -0.5f, 1.5f, 1.5f), e)
    }

    @Test
    fun containsAndValid() {
        val b = Bounds(0f, 0f, 10f, 10f)
        assertTrue(b.contains(Vec2(5f, 5f)))
        assertFalse(b.contains(Vec2(11f, 5f)))
        assertTrue(b.isValid())
        assertFalse(Bounds.EMPTY.isValid())
    }
}
