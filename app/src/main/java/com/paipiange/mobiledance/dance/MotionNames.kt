package com.paipiange.mobiledance.dance

import java.util.Locale

/** 按系统语言选择动作显示名：中文环境用中文名，其余用英文名（缺英文时回退中文）。 */
fun localizedMotionName(zh: String, en: String): String =
    if (Locale.getDefault().language.startsWith("zh")) zh else en.ifBlank { zh }
