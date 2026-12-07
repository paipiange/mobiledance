package com.paipiange.dancecore.model

/** 17 关节点内部标准骨骼。 */
enum class Joint(val key: String) {
    NOSE("nose"),
    NECK("neck"),
    ROOT("root"),
    LSHO("lsho"),
    RSHO("rsho"),
    LELB("lelb"),
    RELB("relb"),
    LWRI("lwri"),
    RWRI("rwri"),
    LHIP("lhip"),
    RHIP("rhip"),
    LKNE("lkne"),
    RKNE("rkne"),
    LANK("lank"),
    RANK("rank"),
    LEAR("lear"),
    REAR("rear");

    companion object {
        const val COUNT = 17

        private val byKey = entries.associateBy { it.key }
        fun fromKey(k: String): Joint? = byKey[k]

        /** V1 生产动作要求的 15 个核心关节。 */
        val REQUIRED = listOf(
            NOSE, NECK, ROOT, LSHO, RSHO, LELB, RELB, LWRI, RWRI,
            LHIP, RHIP, LKNE, RKNE, LANK, RANK
        )
    }
}
