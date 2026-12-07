package com.paipiange.dancecore.engine

import com.paipiange.dancecore.math.Bounds
import com.paipiange.dancecore.math.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StageMapperTest {

    private val bounds = Bounds(0.2f, 0.1f, 0.8f, 0.9f)

    @Test
    fun mapsToCenterPreservingAspect() {
        val t = StageMapper.compute(bounds, stageW = 1000f, stageH = 2000f, stageScale = 1f, iconMarginNormalized = 0f)
        // 宽度受限：min(1000/0.6, 2000/0.8) = 1666.7
        assertEquals(1666.7f, t.scale, 1f)
        val center = t.map(Vec2(0.5f, 0.5f))
        assertEquals(500f, center.x, 1f)
        assertEquals(1000f, center.y, 1f)
    }

    @Test
    fun stageScaleShrinksContent() {
        val full = StageMapper.compute(bounds, 1000f, 1000f, 1f, 0f)
        val half = StageMapper.compute(bounds, 1000f, 1000f, 0.5f, 0f)
        assertTrue(half.scale < full.scale)
        assertEquals(full.scale / 2f, half.scale, 0.5f)
    }

    @Test
    fun iconMarginExpandsBounds() {
        val noMargin = StageMapper.compute(bounds, 1000f, 1000f, 1f, 0f)
        val withMargin = StageMapper.compute(bounds, 1000f, 1000f, 1f, 0.05f)
        assertTrue(withMargin.scale < noMargin.scale)
    }

    @Test
    fun extremeBoundsFallback() {
        val empty = StageMapper.compute(Bounds.EMPTY, 1000f, 1000f, 0.65f, 0f)
        assertTrue(empty.scale > 0f)
        assertTrue(empty.scale.isFinite())
    }

    @Test
    fun ensureInsidePushesContentBack() {
        val t = StageMapper.compute(bounds, 1000f, 1000f, 1f, 0f)
        // 人为制造越界内容
        val outside = Bounds(-1f, -1f, 0f, 0f)
        val fixed = StageMapper.ensureInside(t, 1000f, 1000f, outside)
        val mapped = fixed.map(Vec2(-1f, -1f))
        assertTrue(mapped.x >= -0.01f)
        assertTrue(mapped.y >= -0.01f)
    }

    @Test
    fun wideAndTallStages() {
        val wide = StageMapper.compute(bounds, 4000f, 1000f, 0.65f, 0f)
        assertEquals(0.65f * (1000f / 0.8f), wide.scale, 1f)
        val tall = StageMapper.compute(bounds, 1000f, 4000f, 0.65f, 0f)
        assertEquals(0.65f * (1000f / 0.6f), tall.scale, 1f)
    }
}
