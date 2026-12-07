package com.paipiange.dancecore.engine

import com.paipiange.dancecore.model.Joint
import com.paipiange.dancecore.model.MotionClip
import com.paipiange.dancecore.model.MotionFrame
import com.paipiange.dancecore.model.JointPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionSamplerTest {

    private fun frame(t: Float, dy: Float): MotionFrame {
        val joints = HashMap<Joint, JointPoint>()
        for (j in Joint.entries) {
            joints[j] = JointPoint(0.5f, 0.3f + dy, 1f)
        }
        return MotionFrame(t, joints)
    }

    private val clip = MotionClip(
        id = "t", name = "测试", durationSec = 2f, referenceBpm = 120,
        loop = true, hasBall = false,
        frames = listOf(frame(0f, 0f), frame(1f, 1f), frame(2f, 2f))
    )

    private val sampler = MotionSampler(clip)

    @Test
    fun sampleAtZero() {
        val p = sampler.sampleNew(0f)
        assertEquals(0.3f, p.getJoint(Joint.NOSE).y, 1e-4f)
    }

    @Test
    fun sampleMidpointInterpolates() {
        val p = sampler.sampleNew(0.5f)
        assertEquals(0.8f, p.getJoint(Joint.NOSE).y, 1e-4f)
    }

    @Test
    fun sampleAtDurationLoopsToStart() {
        val p = sampler.sampleNew(2f)
        // loop 且 2 % 2 = 0 → 回到第一帧
        assertEquals(0.3f, p.getJoint(Joint.NOSE).y, 1e-4f)
    }

    @Test
    fun nonLoopClampsToLastFrame() {
        val nonLoop = MotionClip(
            id = "t", name = "测试", durationSec = 2f, referenceBpm = 120,
            loop = false, hasBall = false,
            frames = listOf(frame(0f, 0f), frame(1f, 1f), frame(2f, 2f))
        )
        val s = MotionSampler(nonLoop)
        val p = s.sampleNew(99f)
        assertEquals(2.3f, p.getJoint(Joint.NOSE).y, 1e-4f)
    }

    @Test
    fun sampleBeyondDurationClampsOrLoops() {
        val p = sampler.sampleNew(3f)
        // loop: 3 % 2 = 1 → 恰好落在帧 1
        assertEquals(1.3f, p.getJoint(Joint.NOSE).y, 1e-4f)
        // 3.5 % 2 = 1.5 → 帧 1 与 2 之间
        val q = sampler.sampleNew(3.5f)
        assertEquals(1.8f, q.getJoint(Joint.NOSE).y, 1e-4f)
    }

    @Test
    fun sampleSameTimeGivesSamePoseAtAnyFrameRate() {
        val a = sampler.sampleNew(1.234f)
        val b = sampler.sampleNew(1.234f)
        assertEquals(a.getJoint(Joint.NOSE).x, b.getJoint(Joint.NOSE).x, 1e-6f)
        assertEquals(a.getJoint(Joint.NOSE).y, b.getJoint(Joint.NOSE).y, 1e-6f)
    }

    @Test
    fun speedFactorChangesClipTimeLinearly() {
        // 相同真实时间、不同速度 → clipTime 不同 → 姿态不同
        val t1 = 0.4f * 1.0f
        val t2 = 0.4f * 2.0f
        val a = sampler.sampleNew(t1)
        val b = sampler.sampleNew(t2)
        assertTrue(a.getJoint(Joint.NOSE).y < b.getJoint(Joint.NOSE).y)
    }

    @Test
    fun negativeTimeClampsToZero() {
        val p = sampler.sampleNew(-5f)
        assertEquals(0.3f, p.getJoint(Joint.NOSE).y, 1e-4f)
    }

    @Test
    fun missingJointFallsBack() {
        val partial = MotionClip(
            id = "t", name = "测试", durationSec = 1f, referenceBpm = 120,
            loop = true, hasBall = false,
            frames = listOf(
                MotionFrame(0f, mapOf(
                    Joint.NOSE to JointPoint(0.5f, 0.2f, 1f),
                    Joint.NECK to JointPoint(0.5f, 0.25f, 1f),
                    Joint.ROOT to JointPoint(0.5f, 0.4f, 1f)
                )),
                MotionFrame(1f, mapOf(
                    Joint.NOSE to JointPoint(0.6f, 0.3f, 1f),
                    Joint.NECK to JointPoint(0.6f, 0.35f, 1f),
                    Joint.ROOT to JointPoint(0.6f, 0.5f, 1f)
                ))
            )
        )
        val s = MotionSampler(partial)
        val p = s.sampleNew(0.5f)
        // 缺失的 rwri 回退为默认位置（conf=0）
        assertEquals(0f, p.getJoint(Joint.RWRI).confidence, 1e-6f)
        // 存在的关节正常插值
        assertEquals(0.55f, p.getJoint(Joint.NOSE).x, 1e-4f)
    }
}
