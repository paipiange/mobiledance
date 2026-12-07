package com.paipiange.dancecore.math

import org.junit.Assert.assertEquals
import org.junit.Test

class InterpolationTest {

    @Test
    fun clamp01() {
        assertEquals(0f, Interpolation.clamp01(-1f), 1e-6f)
        assertEquals(1f, Interpolation.clamp01(2f), 1e-6f)
        assertEquals(0.5f, Interpolation.clamp01(0.5f), 1e-6f)
    }

    @Test
    fun smoothstepEndpoints() {
        assertEquals(0f, Interpolation.smoothstep(0f), 1e-6f)
        assertEquals(1f, Interpolation.smoothstep(1f), 1e-6f)
        assertEquals(0.5f, Interpolation.smoothstep(0.5f), 1e-6f)
        assertEquals(0f, Interpolation.smoothstep(-0.5f), 1e-6f)
        assertEquals(1f, Interpolation.smoothstep(1.5f), 1e-6f)
    }

    @Test
    fun lerpAngleShortest_crossesZero() {
        // 350° → 10° 最短路径为 +20°（穿过 0°），中点 360°（≡ 0°）
        assertEquals(360f, Interpolation.lerpAngleShortest(350f, 10f, 0.5f), 1e-4f)
        assertEquals(5f, Interpolation.lerpAngleShortest(10f, 360f, 0.5f), 1e-3f)
    }

    @Test
    fun clampAngle() {
        assertEquals(75f, Interpolation.clampAngle(120f, 75f), 1e-6f)
        assertEquals(-75f, Interpolation.clampAngle(-120f, 75f), 1e-6f)
        assertEquals(45f, Interpolation.clampAngle(45f, 75f), 1e-6f)
    }

    @Test
    fun stepTowards() {
        assertEquals(0.5f, Interpolation.stepTowards(0f, 1f, 0.5f), 1e-6f)
        assertEquals(1f, Interpolation.stepTowards(0.8f, 1f, 0.5f), 1e-6f)
        assertEquals(-0.3f, Interpolation.stepTowards(0f, -1f, 0.3f), 1e-6f)
    }

    @Test
    fun fraction() {
        assertEquals(0.5f, Interpolation.fraction(0f, 10f, 5f), 1e-6f)
        assertEquals(1f, Interpolation.fraction(0f, 10f, 99f), 1e-6f)
        assertEquals(0f, Interpolation.fraction(0f, 10f, -1f), 1e-6f)
    }
}
