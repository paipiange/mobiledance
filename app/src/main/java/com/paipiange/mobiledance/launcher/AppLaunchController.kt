package com.paipiange.mobiledance.launcher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.os.Process
import android.os.UserManager

/** 通过 LauncherApps 启动真实应用入口；sourceBounds 为屏幕坐标。 */
class AppLaunchController(private val context: Context) {

    private val launcherApps: LauncherApps =
        context.getSystemService(LauncherApps::class.java)!!
    private val userManager: UserManager =
        context.getSystemService(UserManager::class.java)!!

    fun launch(key: AppKey, sourceBounds: Rect?): Boolean {
        val component = ComponentName.unflattenFromString(key.componentFlat) ?: return false
        val handle = userManager.getUserForSerialNumber(key.userSerial) ?: return false
        if (handle != Process.myUserHandle()) return false // V1 只支持当前用户
        return try {
            launcherApps.startMainActivity(component, handle, sourceBounds, null)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
