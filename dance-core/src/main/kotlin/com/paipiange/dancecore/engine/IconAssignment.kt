package com.paipiange.dancecore.engine

/**
 * 图标槽位：每个人体部位槽由一个图标占据。
 * 分配在会话开始时一次性确定，舞动过程中保持不变（无互换闪烁）。
 */
enum class Slot {
    HEAD, HEAD2,
    TORSO, TORSO2, TORSO3, TORSO4, TORSO5, TORSO6,
    ARM_L, ARM_R,
    ARM_L_U, ARM_L_M, ARM_L_L,
    ARM_R_U, ARM_R_M, ARM_R_L,
    LEG_L, LEG_R,
    LEG_L_U, LEG_L_M, LEG_L_L,
    LEG_R_U, LEG_R_M, LEG_R_L,
    LEG_C,
    SHO_L, SHO_R, HIP_L, HIP_R
}

/**
 * 身体图标数（不含球）→ 槽位计划。严格保证：
 * slots 数量 == 身体图标数；每个 itemId 最多一个槽；左右尽量对称；
 * 数量确定时计划确定（稳定）。
 */
object IconAssignment {

    const val MIN_BODY_ICONS = 5
    const val MAX_BODY_ICONS = 24
    const val MIN_ICONS_WITH_BALL = 6

    private val BASE_5_8 = listOf(
        listOf(Slot.HEAD, Slot.TORSO, Slot.ARM_L, Slot.ARM_R, Slot.LEG_C),
        listOf(Slot.HEAD, Slot.TORSO, Slot.ARM_L, Slot.ARM_R, Slot.LEG_L, Slot.LEG_R),
        listOf(Slot.HEAD, Slot.TORSO, Slot.ARM_L, Slot.ARM_R, Slot.LEG_L, Slot.LEG_R, Slot.TORSO2),
        listOf(Slot.HEAD, Slot.TORSO, Slot.ARM_L, Slot.ARM_R, Slot.LEG_L, Slot.LEG_R, Slot.TORSO2, Slot.TORSO3)
    )

    private val BASE_9 = listOf(
        Slot.HEAD, Slot.TORSO,
        Slot.ARM_L_U, Slot.ARM_L_L, Slot.ARM_R_U, Slot.ARM_R_L,
        Slot.LEG_L, Slot.LEG_R, Slot.TORSO2
    )

    private val BASE_12 = listOf(
        Slot.HEAD, Slot.TORSO,
        Slot.ARM_L_U, Slot.ARM_L_L, Slot.ARM_R_U, Slot.ARM_R_L,
        Slot.LEG_L_U, Slot.LEG_L_L, Slot.LEG_R_U, Slot.LEG_R_L,
        Slot.TORSO2, Slot.TORSO3
    )

    private val EXTRA_11_15 = listOf(
        Slot.HEAD2, Slot.TORSO4, Slot.ARM_L_M, Slot.ARM_R_M, Slot.LEG_L_M
    )

    private val EXTRA_16_24 = listOf(
        Slot.LEG_R_M, Slot.TORSO5, Slot.TORSO6, Slot.SHO_L, Slot.SHO_R, Slot.HIP_L, Slot.HIP_R
    )

    fun planFor(bodyIconCount: Int): List<Slot> {
        require(bodyIconCount in MIN_BODY_ICONS..MAX_BODY_ICONS) {
            "身体图标数 $bodyIconCount 超出 $MIN_BODY_ICONS..$MAX_BODY_ICONS"
        }
        if (bodyIconCount <= 8) {
            return BASE_5_8[bodyIconCount - 5]
        }
        if (bodyIconCount == 9) {
            return BASE_9
        }
        if (bodyIconCount == 10) {
            return BASE_9 + Slot.TORSO3
        }
        if (bodyIconCount == 11) {
            return BASE_9 + listOf(Slot.HEAD2, Slot.TORSO4)
        }
        if (bodyIconCount == 12) {
            return BASE_12
        }
        val plan = ArrayList<Slot>(bodyIconCount)
        plan.addAll(BASE_12)
        val need = bodyIconCount - 12
        plan.addAll(EXTRA_11_15.take(need.coerceAtMost(EXTRA_11_15.size)))
        if (need > EXTRA_11_15.size) {
            plan.addAll(EXTRA_16_24.take(need - EXTRA_11_15.size))
        }
        return plan
    }

    /** 身体图标是否参与（球图标不占用身体槽）。 */
    fun isValidBodyCount(bodyIcons: Int, hasBall: Boolean): Boolean =
        bodyIcons >= if (hasBall) MIN_ICONS_WITH_BALL - 1 else MIN_BODY_ICONS
}
