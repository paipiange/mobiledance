package com.paipiange.dancecore.tempo

import org.junit.Assert.assertEquals
import org.junit.Test

class TempoMathTest {

    @Test
    fun factorIsRatioOfBpm() {
        assertEquals(1f, TempoMath.factorFor(120f, 120), 1e-4f)
        // 60/120 = 0.5 → 低于下限，clamp 到 MIN_FACTOR
        assertEquals(TempoMath.MIN_FACTOR, TempoMath.factorFor(60f, 120), 1e-4f)
    }

    @Test
    fun factorClamped() {
        assertEquals(TempoMath.MIN_FACTOR, TempoMath.factorFor(10f, 120), 1e-4f)
        assertEquals(TempoMath.MAX_FACTOR, TempoMath.factorFor(400f, 120), 1e-4f)
    }

    @Test
    fun invalidReferenceBpmSafe() {
        // 参考 BPM 为 0 时按 30 兜底：0/30 → clamp 到 MIN
        assertEquals(TempoMath.MIN_FACTOR, TempoMath.factorFor(0f, 0), 1e-4f)
        assertEquals(TempoMath.MAX_FACTOR, TempoMath.factorFor(400f, 0), 1e-4f)
    }
}
