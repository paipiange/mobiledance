package com.paipiange.mobiledance.launcher

import android.app.Activity
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * HOME 角色管理。角色由用户在系统界面授予，本应用不强制修改系统角色；
 * “换回原桌面”始终通过系统 HOME 设置由用户自己选择。
 */
class HomeRoleController(private val context: Context) {

    private val roleManager: RoleManager? =
        runCatching { context.getSystemService(RoleManager::class.java) }.getOrNull()

    fun isRoleAvailable(): Boolean =
        roleManager?.let { runCatching { it.isRoleAvailable(RoleManager.ROLE_HOME) }.getOrDefault(false) }
            ?: false

    fun isRoleHeld(): Boolean =
        roleManager?.let {
            runCatching { it.isRoleAvailable(RoleManager.ROLE_HOME) && it.isRoleHeld(RoleManager.ROLE_HOME) }
                .getOrDefault(false)
        } ?: false

    fun createRequestIntent(): Intent? =
        if (isRoleAvailable()) {
            runCatching { roleManager!!.createRequestRoleIntent(RoleManager.ROLE_HOME) }.getOrNull()
        } else null

    fun openHomeSettings() {
        try {
            context.startActivity(
                Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: ActivityNotFoundException) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: ActivityNotFoundException) {
                // 极端 ROM 无设置入口：不循环弹窗
            }
        }
    }

    /** 以 HOME intent 进入真实桌面。 */
    fun openRealHome(activity: Activity) {
        activity.startActivity(
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        activity.finish()
    }
}
