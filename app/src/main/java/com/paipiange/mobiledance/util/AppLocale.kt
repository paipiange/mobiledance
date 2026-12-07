package com.paipiange.mobiledance.util

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * 应用内语言设置（设置页可选：跟随系统 / 简体中文 / English）。
 * 用 SharedPreferences 同步读取（attachBaseContext 阶段不可等待 DataStore），
 * 每次设置变更后通过 Activity.onResume 比对 appliedTag 自动重建界面。
 */
object AppLocale {

    const val TAG_SYSTEM = "system"
    const val TAG_ZH = "zh"
    const val TAG_EN = "en"

    /** 当前进程生效的语言 tag（attachBaseContext 时更新）。 */
    @Volatile
    var appliedTag: String = TAG_SYSTEM
        private set

    private const val PREFS = "app_locale"
    private const val KEY = "language"

    fun currentTag(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, TAG_SYSTEM) ?: TAG_SYSTEM

    fun setTag(context: Context, tag: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, tag).apply()
    }

    /** 在 attachBaseContext 中调用：按已保存语言包装 Context（同步）。 */
    fun wrap(base: Context): Context {
        val tag = currentTag(base)
        appliedTag = tag
        if (tag == TAG_SYSTEM) return base
        val locale = if (tag == TAG_ZH) Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
