package com.paipiange.mobiledance.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache

/**
 * 应用图标位图缓存：按 component/用户/density/包更新时间作键，
 * LruCache 按字节计（初始 24 MiB），不每帧解码。
 */
class IconCache(private val context: Context) {

    private val maxBytes = 24 * 1024 * 1024
    private val iconSizePx: Int =
        (56f * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)

    private val cache = object : LruCache<String, Bitmap>(maxBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            value.rowBytes * value.height
    }

    fun loadIcon(info: LauncherActivityInfo, key: AppKey): Bitmap {
        val densityDpi = context.resources.displayMetrics.densityDpi
        val cacheKey = "${key.componentFlat}|${key.userSerial}|$densityDpi|${lastUpdateTime(info)}"
        cache.get(cacheKey)?.let { return it }
        val drawable: Drawable? = runCatching { info.getBadgedIcon(densityDpi) }.getOrNull()
        val bitmap = Bitmap.createBitmap(iconSizePx, iconSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (drawable != null) {
            drawable.setBounds(0, 0, iconSizePx, iconSizePx)
            drawable.draw(canvas)
        }
        cache.put(cacheKey, bitmap)
        return bitmap
    }

    fun clear() = cache.evictAll()

    /** 某包变更（更新/重装）后作废其全部位图，下次加载用新的 lastUpdateTime 键重取。 */
    fun evictPackage(packageName: String) {
        val prefix = "$packageName/"
        for (k in cache.snapshot().keys) {
            if (k.startsWith(prefix)) cache.remove(k)
        }
    }

    @Suppress("DEPRECATION")
    private fun lastUpdateTime(info: LauncherActivityInfo): Long = runCatching {
        context.packageManager.getPackageInfo(info.applicationInfo.packageName, 0).lastUpdateTime
    }.getOrDefault(0L)

    fun onTrimMemory(level: Int) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            cache.evictAll()
        } else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            cache.trimToSize(maxBytes / 2)
        }
    }
}
