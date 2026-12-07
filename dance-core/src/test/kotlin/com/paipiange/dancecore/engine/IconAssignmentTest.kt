package com.paipiange.dancecore.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconAssignmentTest {

    @Test
    fun planSizesMatchForAllSupportedCounts() {
        for (n in 5..24) {
            val plan = IconAssignment.planFor(n)
            assertEquals("n=$n 槽位数不匹配", n, plan.size)
        }
    }

    @Test
    fun planIsDeterministic() {
        for (n in 5..24) {
            assertEquals("n=$n 计划不稳定", IconAssignment.planFor(n), IconAssignment.planFor(n))
        }
    }

    @Test
    fun noDuplicateSlots() {
        for (n in 5..24) {
            val plan = IconAssignment.planFor(n)
            assertEquals("n=$n 存在重复槽", plan.size, plan.toSet().size)
        }
    }

    @Test
    fun headAndTorsoAlwaysPresent() {
        for (n in 5..24) {
            val plan = IconAssignment.planFor(n)
            assertTrue("n=$n 缺头部", Slot.HEAD in plan)
            assertTrue("n=$n 缺躯干", plan.any { it.name.startsWith("TORSO") })
        }
    }

    @Test
    fun limbsBalancedLeftRight() {
        for (n in 5..24) {
            val plan = IconAssignment.planFor(n)
            val left = plan.count { it.name.startsWith("ARM_L") || it.name.startsWith("LEG_L") }
            val right = plan.count { it.name.startsWith("ARM_R") || it.name.startsWith("LEG_R") }
            assertTrue("n=$n 左右不平衡 L=$left R=$right", kotlin.math.abs(left - right) <= 1)
        }
    }

    @Test
    fun smallCountsUseSimpleLimbs() {
        val five = IconAssignment.planFor(5)
        assertEquals(listOf(Slot.HEAD, Slot.TORSO, Slot.ARM_L, Slot.ARM_R, Slot.LEG_C), five)
        val six = IconAssignment.planFor(6)
        assertTrue(Slot.LEG_L in six && Slot.LEG_R in six)
    }

    @Test
    fun ballValidation() {
        assertTrue(IconAssignment.isValidBodyCount(5, hasBall = true))   // 5 身体 + 球 = 6 总
        assertTrue(!IconAssignment.isValidBodyCount(4, hasBall = true))
        assertTrue(IconAssignment.isValidBodyCount(5, hasBall = false))
        assertTrue(!IconAssignment.isValidBodyCount(4, hasBall = false))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTooFew() {
        IconAssignment.planFor(4)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTooMany() {
        IconAssignment.planFor(25)
    }
}
