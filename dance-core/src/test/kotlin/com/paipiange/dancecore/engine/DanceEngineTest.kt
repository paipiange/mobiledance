package com.paipiange.dancecore.engine

import com.paipiange.dancecore.model.BallState
import com.paipiange.dancecore.model.Joint
import com.paipiange.dancecore.model.JointPoint
import com.paipiange.dancecore.model.MotionClip
import com.paipiange.dancecore.model.MotionFrame
import com.paipiange.dancecore.model.PoseBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DanceEngineTest {

    private fun frame(t: Float, ball: BallState? = null): MotionFrame {
        val joints = HashMap<Joint, JointPoint>()
        for (j in Joint.entries) {
            joints[j] = JointPoint(0.5f, 0.1f + j.ordinal * 0.03f, 1f)
        }
        return MotionFrame(t, joints, ball)
    }

    private fun clip(hasBall: Boolean): MotionClip = MotionClip(
        id = "t", name = "测试", durationSec = 1f, referenceBpm = 120,
        loop = true, hasBall = hasBall,
        frames = listOf(
            frame(0f, if (hasBall) BallState(0.5f, 0.3f, 0.05f, 1f) else null),
            frame(1f, if (hasBall) BallState(0.55f, 0.35f, 0.05f, 1f) else null)
        )
    )

    @Test
    fun slotPlanMatchesCount() {
        for (n in 5..24) {
            val e = DanceEngine(clip(false), n, hasBallIcon = false,
                stageW = 1080f, stageH = 2000f, stageScale = 0.65f, iconWidthPx = 56f)
            assertEquals(n, e.slots.size)
            assertEquals(n, e.totalIcons)
        }
    }

    @Test
    fun ballOccupiesLastIndex() {
        val e = DanceEngine(clip(true), 6, hasBallIcon = true,
            stageW = 1080f, stageH = 2000f, stageScale = 0.65f, iconWidthPx = 56f)
        assertEquals(7, e.totalIcons)
        val buf = PoseBuffer(e.totalIcons)
        e.sampleInto(0f, buf)
        // 球在最后一位，且不重复占身体槽（前 6 个是身体）
        assertTrue(buf.alpha[6] > 0.9f)
        assertTrue(buf.cx[6] > 0f && buf.cy[6] > 0f)
    }

    @Test
    fun allPosesStayInsideStage() {
        val e = DanceEngine(clip(true), 12, hasBallIcon = true,
            stageW = 1080f, stageH = 2000f, stageScale = 0.65f, iconWidthPx = 56f)
        val buf = PoseBuffer(e.totalIcons)
        var t = 0f
        while (t < 1f) {
            e.sampleInto(t, buf)
            for (i in 0 until e.totalIcons) {
                assertTrue("t=$t i=$i x=${buf.cx[i]}", buf.cx[i] >= -1f && buf.cx[i] <= 1081f)
                assertTrue("t=$t i=$i y=${buf.cy[i]}", buf.cy[i] >= -1f && buf.cy[i] <= 2001f)
                assertTrue(buf.alpha[i] in 0f..1f)
            }
            t += 0.1f
        }
    }

    @Test
    fun rotationsClamped() {
        val e = DanceEngine(clip(false), 9, hasBallIcon = false,
            stageW = 1080f, stageH = 2000f, stageScale = 0.65f, iconWidthPx = 56f)
        val buf = PoseBuffer(e.totalIcons)
        var t = 0f
        while (t < 1f) {
            e.sampleInto(t, buf)
            for (i in 0 until e.totalIcons) {
                assertTrue(buf.rotationDeg[i] >= -75.01f && buf.rotationDeg[i] <= 75.01f)
            }
            t += 0.1f
        }
    }

    @Test
    fun baseScaleClampedToClickableRange() {
        val tiny = DanceEngine(clip(false), 24, hasBallIcon = true,
            stageW = 100f, stageH = 100f, stageScale = 0.4f, iconWidthPx = 56f)
        assertTrue(tiny.baseScale >= 0.4f)
        val huge = DanceEngine(clip(false), 5, hasBallIcon = false,
            stageW = 8000f, stageH = 8000f, stageScale = 0.85f, iconWidthPx = 56f)
        assertTrue(huge.baseScale <= 1.0f)
    }

    @Test
    fun ballSpinAdvances() {
        val e = DanceEngine(clip(true), 6, hasBallIcon = true,
            stageW = 1080f, stageH = 2000f, stageScale = 0.65f, iconWidthPx = 56f)
        val buf = PoseBuffer(e.totalIcons)
        e.sampleInto(0f, buf)
        val before = buf.rotationDeg[6]
        e.advanceSpin(0.5f)
        e.sampleInto(0f, buf)
        val after = buf.rotationDeg[6]
        val delta = PoseBuffer.shortestAngleDelta(before, after)
        // 0.5s × 540°/s = 270° 自转；最短角差归一化到 [-180,180] 为 -90
        assertEquals(90f, kotlin.math.abs(delta), 1f)
    }

    @Test
    fun deterministicSampling() {
        val e = DanceEngine(clip(true), 10, hasBallIcon = true,
            stageW = 1080f, stageH = 2000f, stageScale = 0.65f, iconWidthPx = 56f)
        val a = PoseBuffer(e.totalIcons)
        val b = PoseBuffer(e.totalIcons)
        e.sampleInto(0.42f, a)
        e.sampleInto(0.42f, b)
        for (i in 0 until e.totalIcons) {
            assertEquals(a.cx[i], b.cx[i], 1e-6f)
            assertEquals(a.cy[i], b.cy[i], 1e-6f)
            assertEquals(a.rotationDeg[i], b.rotationDeg[i], 1e-6f)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInsufficientBuffer() {
        val e = DanceEngine(clip(false), 8, hasBallIcon = false,
            stageW = 1080f, stageH = 2000f, stageScale = 0.65f, iconWidthPx = 56f)
        e.sampleInto(0f, PoseBuffer(4))
    }
}
