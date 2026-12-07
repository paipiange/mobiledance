package com.paipiange.mobiledance.home

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.View.GONE
import android.view.View.VISIBLE
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.paipiange.mobiledance.dance.DanceController
import com.paipiange.mobiledance.dance.DanceUiState
import com.paipiange.mobiledance.dance.MotionAssetRepository
import com.paipiange.mobiledance.drawer.DrawerView
import com.paipiange.mobiledance.launcher.AndroidAppRepository
import com.paipiange.mobiledance.launcher.AppKey
import com.paipiange.mobiledance.launcher.AppLaunchController
import com.paipiange.mobiledance.launcher.IconCache
import com.paipiange.mobiledance.launcher.LaunchableApp
import com.paipiange.mobiledance.R
import com.paipiange.mobiledance.storage.CONTAINER_DOCK
import com.paipiange.mobiledance.storage.CONTAINER_WORKSPACE
import com.paipiange.mobiledance.storage.LayoutMetaEntity
import com.paipiange.mobiledance.storage.LayoutRepository
import com.paipiange.mobiledance.storage.LauncherSettings
import com.paipiange.mobiledance.storage.SettingsRepository
import com.paipiange.mobiledance.storage.WorkspaceItemEntity
import com.paipiange.mobiledance.storage.WorkspacePageEntity
import com.paipiange.mobiledance.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 桌面编排器：串联 Room 布局流、应用目录流与视图层。
 * 正常态与舞蹈态分离：这里只管理正常布局；舞蹈由 DanceController 驱动同一批 View。
 */
class HomeController(
    private val activity: HomeActivity,
    private val appRepo: AndroidAppRepository,
    private val layoutRepo: LayoutRepository,
    private val settingsRepo: SettingsRepository,
    private val iconCache: IconCache,
    private val launchController: AppLaunchController
) {

    companion object {
        const val COLS = 4
        const val DEFAULT_ROWS = 5
        const val MIN_ROWS = 4
        const val MAX_ROWS = 7
        const val CELL_DP = 112f
        const val DOCK_HEIGHT_DP = 80f
        const val TOP_BAR_DP = 56f

        /** 本次进程已提示过的新版本 tag（启动静默检查只提示一次）。 */
        private var lastUpdateToastTag: String? = null
    }

    lateinit var pager: WorkspacePagerView
        private set
    lateinit var dock: DockView
        private set
    lateinit var topBar: TopBarView
        private set
    lateinit var drawer: DrawerView
        private set
    lateinit var drag: DragController
        private set
    lateinit var removeZone: TextView
        private set
    private lateinit var indicator: TextView
    private var previewCard: FrameLayout? = null
    private var previewView: MotionPreviewView? = null
    private var previewName: TextView? = null
    private var contentRoot: ViewGroup? = null
    private var loadingView: TextView? = null

    /** M3 起由 buildViews 注入真实舞蹈控制器。 */
    var danceController: DanceController? = null
        private set

    var onShowToast: (String) -> Unit = {}

    private val updateManager by lazy { UpdateManager(activity) }

    private var pageIds: List<String> = emptyList()
    private var currentRows = DEFAULT_ROWS
    private var lastState: LayoutState? = null
    private var settings = LauncherSettings()
    private var rowsBusy = false
    private var lastPagerW = 0
    private var lastPagerH = 0

    private val labels = HashMap<AppKey, String>()
    private val appsByKey = HashMap<AppKey, LaunchableApp>()
    private val icons = HashMap<AppKey, Drawable>()
    private val loadingKeys = HashSet<AppKey>()

    /** 各包 lastUpdateTime 快照：变化即作废该包内存图标缓存并重载（应用更新换图标场景）。 */
    private val packageTimes = HashMap<String, Long>()
    /** 图标加载代次：包缓存作废时递增，使在途的旧加载结果作废。 */
    private val iconStamps = HashMap<AppKey, Long>()
    private var stampCounter = 0L

    private data class LayoutState(
        val pages: List<WorkspacePageEntity>,
        val items: Map<String, List<WorkspaceItemEntity>>,
        val dockItems: List<WorkspaceItemEntity>,
        val meta: LayoutMetaEntity?
    )

    fun buildViews(): ViewGroup {
        val root = FrameLayout(activity).apply {
            clipChildren = false
            clipToPadding = false
        }

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        topBar = TopBarView(activity).apply {
            setNormalMode()
            onStartDance = { startDanceRequest() }
            onNextDance = { danceController?.nextClip() }
            onPauseResume = { danceController?.togglePause() }
            onStopDance = { danceController?.stop() }
            onSpeedTap = { danceController?.cycleSpeed() }
            onOpenDrawer = { openDrawer() }
            onOpenSettings = {
                topBar.setUpdateBadge(false)
                activity.startActivity(
                    android.content.Intent(activity, com.paipiange.mobiledance.settings.SettingsActivity::class.java)
                )
            }
            onExit = {
                danceController?.forceRestore()
                activity.finishAffinity()
                // HOME 任务被关闭后系统会立即重启 HomeActivity，需随后结束进程才能真正退出；
                // 下次按 Home 键仍会冷启动本应用（它仍是默认桌面）。
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    android.os.Process.killProcess(android.os.Process.myPid())
                }, 150)
            }
        }

        drag = DragController(activity, this)

        pager = WorkspacePagerView(
            activity,
            onIconClick = { onIconClicked(it) },
            dragHost = drag
        ).apply {
            onPageChanged = { page -> onPageChanged(page) }
            onPagerSizeChanged = { w, h -> onPagerSizeChanged(w, h) }
        }

        dock = DockView(
            activity,
            onIconClick = { onIconClicked(it) },
            dragHost = drag
        )

        danceController = DanceController(
            settingsProvider = { settings },
            motionRepo = MotionAssetRepository(activity),
            pageProvider = { pager.currentPageView() },
            stageProvider = { pager.width to pager.height },
            launchApp = { key, bounds -> launchApp(key, bounds) },
            onUiState = { ui: DanceUiState ->
                if (ui.active) {
                    topBar.setDanceMode(ui.motionName, ui.speed, ui.paused)
                    previewName?.text = ui.motionName
                    previewCard?.visibility = VISIBLE
                } else {
                    topBar.setNormalMode()
                    previewCard?.visibility = GONE
                }
            },
            onActiveChanged = { active ->
                pager.danceLocked = active
                dock.danceLocked = active
            },
            onSpeedPersist = { v ->
                activity.lifecycleScope.launch { settingsRepo.setSpeed(v) }
            },
            onToast = { msg -> onShowToast(msg) },
            toastStageNotReady = activity.getString(R.string.dance_stage_not_ready),
            toastMotionUnavailable = activity.getString(R.string.dance_motion_unavailable),
            toastNotEnoughIcons = { n -> activity.getString(R.string.dance_not_enough_icons, n) },
            onPreviewFrame = { clip, t ->
                previewView?.setClip(clip)
                previewView?.setTime(t)
            },
            onMotionPersist = { id ->
                activity.lifecycleScope.launch { settingsRepo.setMotionId(id) }
            }
        )

        indicator = TextView(activity).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.argb(200, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setShadowLayer(2f, 0f, 1f, Color.argb(140, 0, 0, 0))
        }

        removeZone = TextView(activity).apply {
            text = activity.getString(R.string.home_remove_zone)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            visibility = GONE
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.argb(230, 176, 40, 40))
                cornerRadius = dp(18).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40), Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = dp(6) }
            isClickable = false
            elevation = dp(6).toFloat()
        }

        content.addView(
            topBar,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        content.addView(
            pager,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        content.addView(
            indicator,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(16))
        )
        content.addView(
            dock,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(DOCK_HEIGHT_DP))
        )

        drawer = DrawerView(
            activity,
            onLaunch = { app -> launchApp(app.key, null) },
            onAddToDesktop = { app -> addFromDrawer(app) },
            loadIcon = { app, iv -> loadIconInto(app.key, iv) },
            onRefresh = { refreshAllIcons() }
        )

        root.addView(content, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(drawer, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(removeZone)

        // 姿势小预览卡：跳舞时显示当前动作火柴人（左下角，不参与编舞）
        val card = FrameLayout(activity).apply {
            visibility = GONE
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.argb(150, 16, 12, 32))
                cornerRadius = dp(14).toFloat()
            }
            elevation = dp(4).toFloat()
            isClickable = false
        }
        val pv = MotionPreviewView(activity)
        val pn = TextView(activity).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setShadowLayer(2f, 0f, 1f, Color.argb(140, 0, 0, 0))
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(4), 0, dp(4), 0)
        }
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
            addView(pv, LinearLayout.LayoutParams(dp(104), dp(104)))
            addView(pn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(20)))
        }
        card.addView(col)
        root.addView(card, FrameLayout.LayoutParams(
            dp(120), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START
        ).apply {
            topMargin = dp(TOP_BAR_DP)
            leftMargin = dp(8)
        })
        previewCard = card
        previewView = pv
        previewName = pn
        contentRoot = root
        return root
    }

    fun applySystemBarInsets(topInset: Int, bottomInset: Int) {
        topBar.setPadding(0, topInset, 0, 0)
        topBar.requestLayout()
        dock.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(DOCK_HEIGHT_DP) + bottomInset)
        dock.requestLayout()
        removeZone.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(40), Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply { topMargin = dp(6) + topInset }
        removeZone.requestLayout()
        previewCard?.layoutParams = FrameLayout.LayoutParams(
            dp(120), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START
        ).apply {
            topMargin = dp(TOP_BAR_DP) + topInset
            leftMargin = dp(8)
        }
        previewCard?.requestLayout()
    }

    fun start(scope: CoroutineScope) {
        scope.launch {
            settingsRepo.settings.collect { s ->
                settings = s
                lastState?.let { render(it) }
            }
        }
        scope.launch {
            appRepo.catalog.collect { catalog -> onCatalog(catalog) }
        }
        scope.launch {
            combine(
                layoutRepo.observePages(),
                itemsByPages(),
                layoutRepo.observeDock(),
                layoutRepo.observeMeta()
            ) { pages, items, dockItems, meta ->
                LayoutState(pages, items, dockItems, meta)
            }.collect { state -> render(state) }
        }
        scope.launch {
            // 首次初始化：等应用列表加载后原子填充。
            // 只填用户自己安装的应用（按安装时间升序，先装的在前），
            // 系统应用留在抽屉里不自动上桌面；全部是系统应用时才兜底全量填充。
            val catalog = withTimeoutOrNull(15000) {
                appRepo.catalog.first { it.apps.isNotEmpty() }
            } ?: appRepo.catalog.value
            val userApps = catalog.apps.filter { !it.isSystem }.sortedBy { it.installTime }
            val fillApps = if (userApps.isNotEmpty()) userApps else catalog.apps
            layoutRepo.ensureInitialized(fillApps, COLS, currentRows)
        }
        scope.launch {
            // 启动静默检查更新：桌面就绪后后台查一次 GitHub Releases，
            // 有新版本则设置按钮加红点 + toast 提示（本次进程仅提示一次），失败静默。
            delay(5000)
            val latest = updateManager.fetchLatest() ?: return@launch
            val current = updateManager.currentVersion()
            if (!updateManager.isNewer(latest.tag, current)) return@launch
            topBar.setUpdateBadge(true)
            if (lastUpdateToastTag != latest.tag) {
                lastUpdateToastTag = latest.tag
                onShowToast(activity.getString(R.string.update_available_toast, latest.tag))
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun itemsByPages(): Flow<Map<String, List<WorkspaceItemEntity>>> =
        layoutRepo.observePages().flatMapLatest { pages ->
            if (pages.isEmpty()) flowOf(emptyMap())
            else combine(pages.map { p ->
                layoutRepo.observeItems(p.pageId).map { p.pageId to it }
            }) { arr -> arr.toMap() }
        }

    private fun onCatalog(catalog: com.paipiange.mobiledance.launcher.AppCatalog) {
        labels.clear()
        appsByKey.clear()
        for (app in catalog.apps) {
            labels[app.key] = app.label
            appsByKey[app.key] = app
        }
        val gone = icons.keys - labels.keys
        for (k in gone) icons.remove(k)
        // 广播错过（进程死亡期间卸载/禁用）：目录中已不存在的布局项在这里兜底清理
        val danglingPkgs = HashSet<String>()
        lastState?.let { state ->
            fun scan(item: WorkspaceItemEntity) {
                val k = AppKey(item.componentFlat, item.userSerial)
                if (k !in labels) danglingPkgs.add(item.componentFlat.substringBefore('/'))
            }
            state.dockItems.forEach { scan(it) }
            for ((_, items) in state.items) items.forEach { scan(it) }
        }
        if (danglingPkgs.isNotEmpty()) {
            activity.lifecycleScope.launch {
                for (p in danglingPkgs) layoutRepo.removePackage(p)
                layoutRepo.prunePages()
            }
        }
        // 包更新时间变化 → 作废该包图标缓存（应用更新/重装换图标）
        var iconsChanged = false
        for ((pkg, t) in catalog.packageTimes) {
            val prev = packageTimes[pkg]
            if (prev != null && prev != t) {
                refreshIconsForPackage(pkg)
                iconsChanged = true
            }
        }
        packageTimes.clear()
        packageTimes.putAll(catalog.packageTimes)
        loadingKeys.clear()
        drawer.setApps(catalog.apps)
        if (iconsChanged) drawer.refreshIcons()
        // 为工作区与 Dock 的每个 key 异步加载图标
        val needed = HashSet<AppKey>()
        lastState?.let { state ->
            for (item in state.dockItems) needed.add(AppKey(item.componentFlat, item.userSerial))
            for ((_, items) in state.items) {
                for (item in items) needed.add(AppKey(item.componentFlat, item.userSerial))
            }
        }
        for (key in needed) loadIconInto(key, null)
        lastState?.let { render(it) }
    }

    /** 包更新：清掉该包内存图标与位图缓存，逐 key 抬升代次让旧的在途加载作废。 */
    private fun refreshIconsForPackage(pkg: String) {
        val prefix = "$pkg/"
        for (k in icons.keys.toList().filter { it.componentFlat.startsWith(prefix) }) {
            icons.remove(k)
            iconStamps[k] = ++stampCounter
            loadingKeys.remove(k)
        }
        iconCache.evictPackage(pkg)
    }

    /** 手动全量刷新（抽屉「刷新」按钮）：清空全部图标缓存重新加载。 */
    fun refreshAllIcons() {
        iconCache.clear()
        icons.clear()
        loadingKeys.clear()
        for (k in iconStamps.keys.toList()) iconStamps[k] = ++stampCounter
        drawer.refreshIcons()
        appRepo.refresh()
    }

    private fun loadIconInto(key: AppKey, intoView: View?) {
        val stamp = iconStamps[key] ?: 0L
        if (loadingKeys.contains(key)) {
            icons[key]?.let { d -> if (intoView is android.widget.ImageView) intoView.setImageDrawable(d) }
            return
        }
        loadingKeys.add(key)
        val scope = activity.lifecycleScope
        scope.launch {
            val info = withContext(Dispatchers.IO) { appRepo.infoFor(key) } ?: return@launch
            val drawable = withContext(Dispatchers.IO) {
                val bmp = iconCache.loadIcon(info, key)
                BitmapDrawable(activity.resources, bmp)
            }
            // 包已更新（代次变了）：丢弃本次旧图标，等待新加载
            if ((iconStamps[key] ?: 0L) != stamp) return@launch
            icons[key] = drawable
            if (intoView is android.widget.ImageView) {
                if (intoView.tag == key.componentFlat) intoView.setImageDrawable(drawable)
            }
            refreshIconViews(key, drawable)
        }
    }

    private fun refreshIconViews(key: AppKey, drawable: Drawable) {
        for (page in pager.allPageViews()) {
            for (v in page.iconViews()) {
                if (v.appKey == key) v.setIconDrawable(drawable)
            }
        }
        for (v in dock.iconViews()) {
            if (v.appKey == key) v.setIconDrawable(drawable)
        }
    }

    private fun render(state: LayoutState) {
        lastState = state
        val meta = state.meta
        if (meta == null || meta.initialized == 0) {
            showLoading()
            return
        }
        hideLoading()
        val pages = state.pages.sortedBy { it.sortOrder }
        pageIds = pages.map { it.pageId }
        if (pages.isEmpty()) return
        // 页面结构变化时重建
        val structureChanged = pager.pageCount() != pages.size ||
            pager.allPageViews().map { it.pageId } != pageIds
        // 页面结构变化（增删页/图标重排）时先复位舞蹈，防止参与 View 被移除后继续驱动
        if (structureChanged && danceController?.isActive() == true) {
            danceController?.forceRestore()
        }
        if (structureChanged) {
            val pageViews = pages.map { p ->
                WorkspacePageView(activity, p.pageId, COLS, meta.gridRows) { onIconClicked(it) }
            }
            pager.rebuild(pageViews)
            updateIndicator()
        }
        val content = WorkspacePageView.IconContent(labels, icons, settings.showLabels)
        for ((i, p) in pages.withIndex()) {
            pager.pageViewAt(i)?.setItems(state.items[p.pageId] ?: emptyList(), content)
        }
        dock.setItems(state.dockItems, content)
        updateIndicator()
    }

    private fun updateIndicator() {
        val total = pager.pageCount().coerceAtLeast(1)
        indicator.text = "${pager.currentPageIndex() + 1}/$total"
    }

    private fun showLoading() {
        if (loadingView == null) {
            loadingView = TextView(activity).apply {
                text = activity.getString(R.string.home_building)
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setBackgroundColor(Color.parseColor("#8016132B"))
            }
            contentRoot?.addView(loadingView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        loadingView?.visibility = VISIBLE
    }

    private fun hideLoading() {
        loadingView?.visibility = GONE
    }

    private fun onIconClicked(view: IconView) {
        if (drag.dragActive) return
        val dc = danceController
        if (dc != null && dc.isActive()) {
            dc.onIconClicked(view)
            return
        }
        launchApp(view.appKey, view.transformedBoundsInWindow())
    }

    private fun launchApp(key: AppKey?, bounds: Rect?) {
        val k = key ?: return
        val ok = launchController.launch(k, bounds)
        if (!ok) {
            appRepo.refresh()
            onShowToast(activity.getString(R.string.home_app_unavailable))
        }
    }

    /** 应用被卸载：安全停止舞蹈、移除布局项并刷新应用列表（D07）。 */
    fun onPackageRemoved(packageName: String) {
        danceController?.forceRestore()
        activity.lifecycleScope.launch {
            layoutRepo.removePackage(packageName)
            appRepo.refresh()
        }
    }

    fun onPackageChanged() {
        appRepo.refresh()
    }

    private fun onPageChanged(page: Int) {
        updateIndicator()
        danceController?.onPageChangeRequested()
    }

    private fun onPagerSizeChanged(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || (w == lastPagerW && h == lastPagerH)) return
        lastPagerW = w
        lastPagerH = h
        val density = activity.resources.displayMetrics.density
        val newRows = ((h / density) / CELL_DP).toInt().coerceIn(MIN_ROWS, MAX_ROWS)
        if (newRows == currentRows || rowsBusy) return
        rowsBusy = true
        activity.lifecycleScope.launch {
            if (newRows < currentRows) {
                layoutRepo.migrateForRows(newRows)
            } else {
                layoutRepo.setRows(newRows)
            }
            currentRows = newRows
            rowsBusy = false
        }
    }

    // ---------- 用户操作 ----------

    private fun startDanceRequest() {
        val dc = danceController ?: return
        if (!dc.isActive()) dc.start()
    }

    fun addFromDrawer(app: LaunchableApp) {
        val page = pager.currentPageView() ?: return
        activity.lifecycleScope.launch {
            val id = layoutRepo.addToWorkspace(page.pageId, app, COLS, currentRows)
            onShowToast(activity.getString(
                if (id != null) R.string.home_added else R.string.home_page_full))
        }
    }

    fun relocateToWorkspace(itemId: String, pageId: String, cellX: Int, cellY: Int) {
        activity.lifecycleScope.launch {
            layoutRepo.relocate(itemId, CONTAINER_WORKSPACE, pageId, cellX, cellY)
        }
    }

    fun relocateToDock(itemId: String, slot: Int) {
        activity.lifecycleScope.launch {
            layoutRepo.relocate(itemId, CONTAINER_DOCK, null, slot, 0)
        }
    }

    fun removeFromDesktop(itemId: String) {
        activity.lifecycleScope.launch {
            layoutRepo.removeItem(itemId)
            layoutRepo.prunePages()
        }
    }

    fun openDrawer() {
        danceController?.stopForDrawer()
        appRepo.refresh() // 打开抽屉即全量校对应用目录（新增/卸载/更新即时可见）
        drawer.open()
    }

    /** 长按菜单查询：按 AppKey 找应用信息（判断是否系统应用）。 */
    fun appForKey(key: AppKey): LaunchableApp? = appsByKey[key]

    fun closeDrawer() {
        drawer.close()
    }

    fun isDrawerOpen(): Boolean = drawer.isOpen()

    fun isDancing(): Boolean = danceController?.isActive() ?: false

    /** Home 键重入/新 Intent：回到正常桌面。 */
    fun resetToNormal() {
        drag.cancel()
        drawer.closeImmediately()
        danceController?.forceRestore()
        pager.cancelTouchState()
        pager.snapToPage(0)
    }

    fun onPause() {
        danceController?.forceRestore()
        drawer.closeImmediately()
        drag.cancel()
    }

    // ---------- 拖拽落点辅助 ----------

    fun currentPageView(): WorkspacePageView? = pager.currentPageView()

    fun dockWindowRect(): Rect? = windowRectOf(dock)
    fun pagerWindowRect(): Rect? = windowRectOf(pager)
    fun removeZoneWindowRect(): Rect? =
        if (removeZone.visibility == VISIBLE) windowRectOf(removeZone) else null

    private fun windowRectOf(v: View): Rect {
        val loc = IntArray(2)
        v.getLocationInWindow(loc)
        return Rect(loc[0], loc[1], loc[0] + v.width, loc[1] + v.height)
    }

    fun dockSlotAt(localX: Float): Int? = dock.slotAt(localX)

    fun showRemoveZone(show: Boolean) {
        removeZone.visibility = if (show) VISIBLE else GONE
        if (!show) updateRemoveZoneHighlight(false)
    }

    fun updateRemoveZoneHighlight(inside: Boolean) {
        removeZone.alpha = if (inside) 1f else 0.65f
    }

    private fun dp(v: Number): Int = (v.toFloat() * activity.resources.displayMetrics.density).toInt()
}
