package com.paipiange.mobiledance.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import com.paipiange.mobiledance.launcher.AndroidAppRepository
import com.paipiange.mobiledance.launcher.AppLaunchController
import com.paipiange.mobiledance.launcher.HomeRoleController
import com.paipiange.mobiledance.launcher.IconCache
import com.paipiange.mobiledance.onboarding.SetupActivity
import com.paipiange.mobiledance.storage.LauncherDatabase
import com.paipiange.mobiledance.storage.LayoutRepository
import com.paipiange.mobiledance.util.AppLocale
import com.paipiange.mobiledance.storage.SettingsRepository

/**
 * 真正的默认桌面：由系统 HOME intent 进入。
 * 即使被外部显式启动，也只在真正持有 HOME 角色时作为桌面运行。
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var role: HomeRoleController
    private lateinit var appRepo: AndroidAppRepository
    private lateinit var home: HomeController
    private lateinit var iconCache: IconCache
    private var redirected = false
    private var uiLangTag: String? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val pkg = intent.data?.schemeSpecificPart ?: return
            when (intent.action) {
                Intent.ACTION_PACKAGE_REMOVED -> {
                    if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                    home.onPackageRemoved(pkg)
                }
                Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_CHANGED ->
                    home.onPackageChanged()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uiLangTag = AppLocale.appliedTag
        role = HomeRoleController(this)
        if (!role.isRoleHeld()) {
            redirectToSetup()
            return
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val db = Room.databaseBuilder(
            applicationContext, LauncherDatabase::class.java, "launcher.db"
        ).build()
        val layoutRepo = LayoutRepository(db, db.layoutDao())
        val settingsRepo = SettingsRepository(applicationContext)
        iconCache = IconCache(applicationContext)
        val launchController = AppLaunchController(applicationContext)
        appRepo = AndroidAppRepository(applicationContext)

        home = HomeController(this, appRepo, layoutRepo, settingsRepo, iconCache, launchController)
        home.onShowToast = { msg ->
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        val root = home.buildViews()
        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            home.applySystemBarInsets(bars.top, bars.bottom)
            insets
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    home.isDrawerOpen() -> home.closeDrawer()
                    home.isDancing() -> home.danceController?.stop()
                    home.drag.dragActive -> home.drag.cancel()
                    else -> { /* Home 桌面不因返回键退出 */ }
                }
            }
        })

        home.start(lifecycleScope)
        appRepo.start()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            this, packageReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        home.resetToNormal()
    }

    override fun onResume() {
        super.onResume()
        if (uiLangTag != AppLocale.appliedTag) {
            recreate()
            return
        }
        if (redirected) return
        if (!role.isRoleHeld()) {
            redirectToSetup()
            return
        }
        appRepo.refresh()
    }

    override fun onPause() {
        super.onPause()
        if (::home.isInitialized) home.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(packageReceiver) }
        if (::appRepo.isInitialized) appRepo.stop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::iconCache.isInitialized) iconCache.onTrimMemory(level)
    }

    private fun redirectToSetup() {
        if (redirected) return
        redirected = true
        startActivity(
            Intent(this, SetupActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        finish()
    }
}
