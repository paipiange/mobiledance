package com.paipiange.mobiledance.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/** 一个可启动入口的唯一标识：component + 用户 serial。 */
data class AppKey(val componentFlat: String, val userSerial: Long)

data class LaunchableApp(
    val key: AppKey,
    val label: String,
    val isSystem: Boolean = false,
    val installTime: Long = 0L
)

data class AppCatalog(
    val apps: List<LaunchableApp>,
    val infos: Map<AppKey, LauncherActivityInfo>,
    /** 各包 lastUpdateTime 快照（IO 线程采集），供图标缓存变化检测。 */
    val packageTimes: Map<String, Long> = emptyMap()
)

/**
 * 当前用户可启动应用仓库。只读取 LauncherApps 可见入口；
 * 注册包事件回调做增量刷新，回到前台时由调用方触发全量校对。
 */
class AndroidAppRepository(private val context: Context) {

    private val launcherApps: LauncherApps =
        context.getSystemService(LauncherApps::class.java)!!
    private val userManager: UserManager =
        context.getSystemService(UserManager::class.java)!!
    private val user: UserHandle = Process.myUserHandle()
    private val userSerial: Long = userManager.getSerialNumberForUser(user)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _catalog = MutableStateFlow<AppCatalog>(AppCatalog(emptyList(), emptyMap()))
    val catalog: StateFlow<AppCatalog> = _catalog

    private val callbackRegistered = AtomicBoolean(false)

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh()
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
    }

    fun start() {
        if (callbackRegistered.compareAndSet(false, true)) {
            launcherApps.registerCallback(callback)
        }
        refresh()
    }

    fun stop() {
        if (callbackRegistered.compareAndSet(true, false)) {
            launcherApps.unregisterCallback(callback)
        }
    }

    /** 全量校对（onResume / 进程重启后调用）。 */
    fun refresh() {
        scope.launch {
            val catalog = loadCatalog()
            _catalog.value = catalog
        }
    }

    fun loadCatalog(): AppCatalog {
        val infos = runCatching { launcherApps.getActivityList(null, user) }
            .getOrDefault(emptyList())
            .filter { it.componentName.packageName != context.packageName }
        val collator = Collator.getInstance(Locale.getDefault())
        val packageTimes = infos.map { it.componentName.packageName }.distinct().associateWith { pkg ->
            @Suppress("DEPRECATION")
            runCatching { context.packageManager.getPackageInfo(pkg, 0).lastUpdateTime }
                .getOrDefault(0L)
        }
        val apps = infos.map { info ->
            val flags = runCatching { info.applicationInfo.flags }.getOrDefault(0)
            LaunchableApp(
                key = AppKey(info.componentName.flattenToString(), userSerial),
                label = info.label?.toString() ?: info.componentName.className,
                isSystem = (flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                installTime = packageTimes[info.componentName.packageName] ?: 0L
            )
        }.sortedWith(
            Comparator { a: LaunchableApp, b: LaunchableApp ->
                val byLabel = collator.compare(a.label, b.label)
                if (byLabel != 0) byLabel else a.key.componentFlat.compareTo(b.key.componentFlat)
            }
        )
        return AppCatalog(
            apps,
            infos.associateBy { AppKey(it.componentName.flattenToString(), userSerial) },
            packageTimes
        )
    }

    fun infoFor(key: AppKey): LauncherActivityInfo? = _catalog.value.infos[key]

    fun currentUserSerial(): Long = userSerial
}
