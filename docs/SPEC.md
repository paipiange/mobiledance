# MobileDance — 安卓真实桌面图标蹦迪技术规格书

> 版本：1.0 | 日期：2026-12-07 | 用途：直接交给 AI 编程 Agent 实施
>
> 目标：开发一个真正可作为 Android 默认 HOME 的桌面启动器。用户按系统 Home 键进入该桌面，真实应用入口图标从各自位置出发，组成一个人形，打篮球、跳舞或摆姿势，然后回到原来的位置。舞动的图标本身仍然是可交互的应用入口，不使用假桌面、重复图标、悬浮窗、动态壁纸或视频冒充效果。

## 0. 给 AI 编程 Agent 的执行指令（必须遵守）

你是一名资深 Android Launcher 和实时动画工程师。请根据本规格完成可编译、可安装、可真实设为系统默认桌面的项目，而不仅是 UI 演示。先读取本文及参考仓库，核实当前 SDK、JDK、Gradle 和依赖兼容性；再按第 18 节里程碑实施。每完成一个阶段运行实际构建及测试，修复失败后继续。不得伪造真机测试结果。

- 项目英文名 `MobileDance`，中文名 `手机桌面蹦迪`，建议 applicationId `com.paipiange.mobiledance`。新项目建议仓库 `paipiange/mobiledance`，不要改动原 DesktopDance 仓库。
- Kotlin 原生 Android，主要动画使用真实 Android View 的变换，不采用 WebView、UniApp、Unity、Flutter 或视频背景实现核心桌面。
- 最低 Android 10（API 29）；compileSdk/targetSdk 选择当前已安装且符合发布渠道要求的稳定版本，至少满足 Android 14+ 的行为设计，不通过降低 targetSdk 绕过系统限制。记录实际版本，不虚构最新版本。
- 全部功能默认离线，无登录、无服务器、无 AI API、无 Root、无 ADB 授权依赖、无无障碍服务、无悬浮窗权限。
- V1 核心验收优先级：真正 HOME > 正常桌面可用 > 真实图标组成小人 > 停止恢复 > 音乐及扩展动作。不能因为扩展功能阻塞核心 APK。
- 必须有明确的停止按钮与退出默认桌面入口；不得阻止用户换回原桌面。
- 不修改原厂 Launcher 的数据库、应用文件、快捷方式或应用图标资源，不偷偷启用角色或权限，不采集应用清单到服务器。
- 先确认许可证。默认实现路线为独立代码 + 自制测试动作；只有确认非商业衍生路线和素材权利后才导入原仓库素材/移植受限代码（详见第 17 节）。
- 提交完整源代码、Gradle Wrapper、README（中文优先）、隐私说明、测试报告和 APK。所有 TODO 必须标为未完成，不得以占位界面宣称实现。

## 1. 目标与不可突破的系统边界

### 1.1 什么是“真正动起来”

Android 中桌面图标不是第三方 App 可以任意操控的系统全局对象，而是当前 Launcher 渲染并管理的应用入口。MobileDance 成为默认 Launcher 后，其 Workspace 中的每个 IconView 都关联真实 `ComponentName` 和用户身份；静止、聚合、跳舞、复位使用**同一个图标 View 实例及同一条启动入口绑定**。动画只改变该 View 的 translation、rotation、scale、alpha，不改 App 文件或安装状态，不将正常桌面盖住再画一份复制图标。

因此用户在按下系统 Home 键之后，看到的就是能跳舞的实际桌面。舞动中的图标可按照第 9 节的点击策略启动 App。原厂 Launcher（小米、华为、vivo、OPPO 等）的图标不能通过普通 App 无权限操纵，其已有布局也没有统一的公开导入接口；首次进入 MobileDance 必须建立自己的一份桌面布局。切换回原厂桌面后原布局仍然存在。

### 1.2 产品范围

| 功能 | V1 必须 | 后续增强 |
|---|---|---|
| 默认 HOME、角色引导、切回原桌面 | 是 | ROM 特定引导 |
| 应用抽屉、搜索、点击启动 | 是 | 分类、快捷方式 |
| 桌面分页、拖动、添加/移除、Dock | 是 | 文件夹、图标包、小组件 |
| 当前页真实图标组成小人、打篮球 | 是 | 多人、跨页编舞 |
| 启动、暂停、停止、原位恢复 | 是 | 动作无缝切换 |
| 数量、大小、速度、固定 BPM、篮球选择 | 是 | 节拍精确对齐 |
| 99 个 AI 姿势 | 仅在授权及资产确认后集成 | 动作包管理 |
| 系统音乐跟随 | V1.1，可选 | 本地音乐、FFT 改进 |
| 导入动作 JSON | V1.1 | 视频提取骨骼、导出 MP4 |
| 锁屏、最近任务、通知栏替换 | 否 | 不自行替换系统能力 |

V1 是可用的轻量桌面，不宣称与所有厂商完整桌面功能等价。默认单用户、手机竖屏；横屏、折叠屏或窗口大小变化时应安全退出舞蹈并重排，而不是崩溃。

## 2. 用户体验与交互

### 2.1 首次启动

1. 用户从安装后的 App 入口进入引导页（不是直接劫持桌面）。说明设置默认桌面的影响、原厂图标布局不会自动迁移、怎样切回。
2. 点击“设置为默认桌面”，发起系统 HOME 角色授权。拒绝时保持引导页，可再次选择或打开系统桌面设置；不循环弹窗。
3. 获得角色后，读取当前用户可启动的应用，构建首次布局。最多 2 页自动填充（每页约 20 项，按实际空间），更多应用在抽屉中，不强制把全部软件铺满桌面。
4. 从系统 Home 键进入实际桌面。默认停止态，不自动跳舞。

### 2.2 正常桌面

- 背景显示系统壁纸（窗口 wallpaper 支持）；失败用内置简单背景，不读取其他 Launcher 的壁纸文件。状态栏和导航栏保持系统正常可用。
- 顶部轻量时钟及“开始蹦迪”入口；工作区图标 4 列，行数根据有效区域计算；底部独立 Dock（最多 4 个真实应用入口）和应用抽屉入口。
- 上滑/点击抽屉按钮打开应用列表；输入名称搜索。左右滑切换桌面页，显示页码。应用抽屉可将应用添加到桌面。
- 长按图标进入编辑：拖动换位置、拖至空格、从桌面移除（不是卸载）；编辑态与舞蹈态互斥。
- 顶部或桌面长按菜单提供桌面设置、恢复原桌面入口。正常模式不保留遮挡图标的舞蹈控制层。

### 2.3 舞蹈模式

点击开始后锁定当前页参与图标及原始位置，约 650 ms 聚合成人形；进入循环舞蹈。第一版仅当前页 Workspace 图标参与，Dock 可作为显式可选项（默认不参与），抽屉及其他页不参与。当前页参与项太少时提示用户添加真实图标，不能悄悄复制图标填满肢体。

- 建议 12–24 个参与图标；允许至少 5 个参与，低数量自动简化肢体；打篮球至少 6 个，其中一个为球。超出上限的真实图标保持原位。
- 开始前可选择动作、参与项、作为篮球的真实 App 图标、速度（0.5–2.0x）、舞台占比（40–85%）、是否显示图标名称。
- 跳舞时显示小型固定控制区：暂停/继续、停止、速度、当前动作。控制区不加入编舞，也不遮住舞动区域。返回键优先停止，打开抽屉或编辑前先停止，按 Home 重入时安全恢复到正常桌面。
- 点击舞动图标使用当前实际变换后的点击区域，先停止/恢复再启动对应 App。避免误触：滑动不触发启动；可选开启“表演锁定”，明确显示此时仅停止按钮可用。默认可点击。
- 停止后约 450 ms 平滑返回原布局。点击停止时始终有响应；紧急情况直接清零变换，无需等动画完成。

### 2.4 UI 参考（文本布局，非实际截图）

```text
正常桌面                              舞蹈桌面
┌───────────────────────┐          ┌───────────────────────┐
│ 系统状态栏            │          │ 系统状态栏            │
│ 17:37     [开始蹦迪]  │          │ 打篮球  [暂停][停止]  │
│                       │          │                       │
│ [A] [B] [C] [D]       │          │          [A]          │
│ [E] [F] [G] [H]       │          │       [B][C][D]  [H] │
│ [I] [J] [K] [L]       │          │    [E]   [F]  [G]     │
│ [M] [N] [O] [P]       │   →      │          [I]          │
│ [Q] [R] [S] [T]       │          │       [J]   [K]       │
│                       │          │     [L]       [M]     │
│         ● ○           │          │    [N]         [O]    │
│ [电话][相机][浏览器]  │          │ [电话][相机][浏览器]  │
│      ↑ 应用抽屉       │          │      速度 1.0×        │
│ 系统导航栏            │          │ 系统导航栏            │
└───────────────────────┘          └───────────────────────┘
```

设计要求：桌面保持简洁，默认沿用壁纸；设置页可用暗黑紫色主题，按钮与文字高对比，适配字体缩放、深色模式和系统导航。控制按钮可触达面积至少 48dp。正常状态开启 TalkBack 读出每个 App 名称；无障碍用户默认关闭自动动画，提供立即停止动作。

## 3. 技术栈及项目组织

| 模块 | 实现 |
|---|---|
| UI | 原生 View/ViewGroup 为 Workspace；设置、抽屉可使用 XML + RecyclerView 或 Compose，V1 统一 Views 更简单 |
| 桌面入口 | RoleManager、HOME Intent、LauncherApps |
| 真实图标 | LauncherActivityInfo、AdaptiveIconDrawable、LruCache |
| 工作区 | 自定义 WorkspaceViewGroup、稳定 IconView、单层坐标 |
| 编舞 | Kotlin 纯数学模块，骨骼采样、骨段分配、PoseBuffer |
| 帧调度 | android.view.Choreographer（与内部 DanceEngine 命名区分） |
| 数据 | Room 保存格位/桌面页，DataStore 保存偏好 |
| 异步 | Kotlin Coroutines、Flow、lifecycleScope |
| 动作 | kotlinx.serialization 或 Moshi 之一，JSON 严格校验 |
| 音频（V1.1） | AudioPlaybackCapture、AudioRecord、MediaProjection、FFT |
| 测试 | JUnit、AndroidX Test、Espresso/UIAutomator、Macrobenchmark 可选 |

推荐先单 app module，纯数学独立 `:dance-core`（JVM，不依赖 Android SDK），避免过早拆过多 module。

```text
mobiledance/
├── app/
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/paipiange/mobiledance/
│       │   ├── onboarding/SetupActivity.kt
│       │   ├── home/HomeActivity.kt
│       │   ├── home/WorkspaceViewGroup.kt
│       │   ├── home/IconView.kt
│       │   ├── home/HomeController.kt
│       │   ├── home/DockView.kt
│       │   ├── home/DragController.kt
│       │   ├── launcher/HomeRoleController.kt
│       │   ├── launcher/AndroidAppRepository.kt
│       │   ├── launcher/AppLaunchController.kt
│       │   ├── launcher/IconCache.kt
│       │   ├── drawer/AppDrawerController.kt
│       │   ├── storage/LauncherDatabase.kt
│       │   ├── storage/LayoutRepository.kt
│       │   ├── storage/SettingsRepository.kt
│       │   ├── dance/DanceController.kt
│       │   ├── dance/FrameScheduler.kt
│       │   ├── dance/ViewPoseRenderer.kt
│       │   ├── dance/MotionAssetRepository.kt
│       │   ├── audio/FixedTempoSource.kt
│       │   ├── audio/PlaybackCaptureService.kt     # V1.1
│       │   └── settings/SettingsActivity.kt
│       ├── assets/motions/                       # 仅授权或独立自制素材
│       └── res/
├── dance-core/src/main/kotlin/
│   ├── model/{MotionClip,MotionFrame,Joint,IconPose}.kt
│   ├── math/{Vec2,Bounds,Interpolation}.kt
│   ├── engine/{DanceEngine,MotionSampler,IconAssignment,StageMapper}.kt
│   └── tempo/{TempoSource,TempoState}.kt
├── docs/{ARCHITECTURE,TEST_REPORT,ASSET_PROVENANCE}.md
├── gradle/libs.versions.toml
├── gradlew
├── gradlew.bat
├── README.md
├── PRIVACY.md
└── LICENSE
```

## 4. 注册为系统桌面（必须完成）

### 4.1 AndroidManifest.xml

下面为关键片段，需整合进实际 manifest，类、theme、图标资源需真实存在。当前用户的可启动 Activity 查询使用有限范围 `<queries>`，不默认申请 `QUERY_ALL_PACKAGES`。Android 12+ 带 Intent filter 的 Activity 必须显式 exported。

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <queries>
        <intent>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent>
    </queries>
    <application android:label="手机桌面蹦迪"
        android:theme="@style/Theme.MobileDance" >
        <activity android:name=".onboarding.SetupActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <activity android:name=".home.HomeActivity"
            android:exported="true"
            android:launchMode="singleTask"
            android:theme="@style/Theme.MobileDance.Home">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.HOME" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </activity>
        <activity android:name=".settings.SettingsActivity"
            android:exported="false" />
    </application>
</manifest>
```

Home theme 可使用 `android:windowShowWallpaper=true`、透明 windowBackground（根据 edge-to-edge 配置及实际 OEM 表现调整），避免截图或申请壁纸读取权限。使用 WindowInsets 计算状态栏、导航栏、显示切口；适配 Android 新版 edge-to-edge 强制行为。不要使用锁屏展示 flag 或模拟系统导航栏。

### 4.2 HOME 角色授权与退出

```kotlin
// 示意：在 SetupActivity 中通过 Activity Result API 注册。
private val homeRoleRequest = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
) { refreshRoleState() }

private fun requestHomeRole() {
    val role = getSystemService(RoleManager::class.java)
    if (role.isRoleAvailable(RoleManager.ROLE_HOME)) {
        if (role.isRoleHeld(RoleManager.ROLE_HOME)) {
            openRealHome()
        } else {
            homeRoleRequest.launch(role.createRequestRoleIntent(RoleManager.ROLE_HOME))
        }
    } else {
        openHomeSettings()
    }
}

private fun openHomeSettings() {
    try {
        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

private fun openRealHome() {
    startActivity(Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    })
    finish()
}
```

`refreshRoleState()` 在授权返回及 `onResume` 重查 `isRoleHeld`，不要仅凭 resultCode 判断；处理 ROM 拒绝或 Activity 不存在的异常。设置页“换回系统桌面”调用 `ACTION_HOME_SETTINGS`，用户自己选择原 Launcher。不得强制改系统角色。HomeActivity 即使被外部显式启动也不得据此宣称自己已成为默认桌面。

测试：通过系统导航键进入，而不是只通过桌面 App 的普通启动入口。`adb shell cmd role get-role-holders --user 0 android.app.role.HOME`（若该 ROM 的 cmd role 无此子命令，使用 `adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME` 或设置界面验证）。仅用于调试，不是用户使用前提。

## 5. 真实应用图标与启动

### 5.1 读取及唯一标识

只读取当前用户可启动入口。`LauncherApps.getActivityList(null, Process.myUserHandle())` 返回 LauncherActivityInfo。一个包可能有多个可启动 Activity，不能只用 packageName 当唯一键；应使用 component + 用户 serial，桌面 itemId 另设 UUID（同一 App 允许用户在不同页面显式添加不同入口，但舞蹈不自动复制）。当前 V1 不访问工作资料、私密空间和隐藏 Profile；未来需另行实现其权限及锁定状态。

```kotlin
data class AppKey(val componentFlat: String, val userSerial: Long)
data class LaunchableApp(val key: AppKey, val label: String)

// 在 IO dispatcher 读取；View 更新回主线程。
val launcherApps = context.getSystemService(LauncherApps::class.java)
val userManager = context.getSystemService(UserManager::class.java)
val user = Process.myUserHandle()
val serial = userManager.getSerialNumberForUser(user)
val apps = launcherApps.getActivityList(null, user)
    .filter { it.componentName.packageName != context.packageName }
    .map { info ->
        LaunchableApp(AppKey(info.componentName.flattenToString(), serial),
            info.label.toString())
    }
```

优先 `LauncherActivityInfo.getBadgedIcon(densityDpi)` 读取可用图标，保留 AdaptiveIconDrawable 的原始视觉或转换为合适尺寸缓存；读取失败显示系统通用图标，不显示虚构 App。以 component、用户、density、包版本/更新时间作为缓存键；缓存 LruCache（按字节计，建议初始 16–32 MiB、低内存动态缩减），不要每帧解码，不把全设备应用列表打印到日志。

排序按本地化 Collator 比较名称，再按 component 稳定排序。抽屉用 DiffUtil/ListAdapter，加载与搜索不要阻塞主线程；应用列表缓存失效时根据包事件增量更新。

### 5.2 点击启动

```kotlin
fun launch(key: AppKey, sourceBounds: Rect?): Boolean {
    val component = ComponentName.unflattenFromString(key.componentFlat) ?: return false
    val handle = userManager.getUserForSerialNumber(key.userSerial) ?: return false
    if (handle != Process.myUserHandle()) return false // V1 scope
    return try {
        launcherApps.startMainActivity(component, handle, sourceBounds, null)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
```

失败时重新查询应用可用状态并提示“应用不可用或已卸载”，不要崩溃。`sourceBounds` 是屏幕坐标，舞动时记录实际变换的区域；不能传 Workspace 局部坐标。对快捷方式/合成入口等实际不支持启动的条目做过滤或错误处理。

### 5.3 安装、更新、卸载监听

使用 `LauncherApps.registerCallback` / `unregisterCallback`，实现 added、removed、changed、available、unavailable。回到前台及进程重启时全量校对，不依赖广播绝不丢失的假设。跳舞时如参与图标被卸载或禁用，立即安全停止，按事务更新布局/列表；不要在帧循环中修改参与数组。新安装应用只进入抽屉（可设置自动添加空位，默认关闭）。真正卸载由系统或用户显式发起。

## 6. 数据模型、桌面布局与持久化

### 6.1 Room（只存正常布局）

```text
workspace_pages
  page_id TEXT PRIMARY KEY
  sort_order INTEGER NOT NULL

workspace_items
  item_id TEXT PRIMARY KEY
  component_flat TEXT NOT NULL
  user_serial INTEGER NOT NULL
  container TEXT NOT NULL      -- WORKSPACE / DOCK
  page_id TEXT                 -- DOCK 为 NULL
  cell_x INTEGER NOT NULL
  cell_y INTEGER NOT NULL
  span_x INTEGER NOT NULL DEFAULT 1
  span_y INTEGER NOT NULL DEFAULT 1
  rank INTEGER NOT NULL DEFAULT 0

layout_meta
  singleton_id INTEGER PRIMARY KEY
  schema_version INTEGER NOT NULL
  layout_revision INTEGER NOT NULL
  grid_columns INTEGER NOT NULL
  grid_rows INTEGER NOT NULL
  initialized INTEGER NOT NULL
```

使用外键和唯一格位约束（例如为 Dock 单独建表或使用非 NULL 的容器标识保证唯一性），DAO 在一个事务内校验碰撞、写入移动/交换、递增 revision。空位、空页处理遵守用户显式编辑；首次填充须原子化，不能每次重启都重建用户桌面。数据库升级必须 migration，不用 destructiveMigration 覆盖用户布局。

DataStore：`motionId`、`speed`、`stageScale`、`iconCount`、`showLabels`、`ballItemId`、`fixedBpm`、`includeDock`、`performanceLock`、`participationIds`、`reduceMotion`。不持久化当前动画坐标、帧索引或“正在跳舞”状态。

### 6.2 布局坐标

数据库记录的是网格索引，不是像素。工作区 View 真实测量完成后计算 `cellWidth`、`cellHeight` 与 padding；格位中心 `(paddingLeft + (col+0.5)*cellWidth, paddingTop + (row+0.5)*cellHeight)`，所有舞蹈坐标在 Workspace 自身的 px 空间计算。dp 只用于 UI 参数。

- 使用 WindowInsets 和测量后的控制区/Dock 高度计算 `safeStageRect`，舞蹈可用范围不包括系统栏、停止按钮、Dock（若参与 Dock 需后续设计共同坐标空间，V1 默认不参与）。
- 容器内 IconView 根节点边界与网格中心对齐；标签占位固定。不同屏幕宽高比、字体大小、横竖屏变化时先停止再重排。若列/行容量变化，按稳定顺序迁移到额外页面，避免覆盖原 item 或丢失。V1 可固定竖屏，但仍要处理系统配置变更。
- 分页：当前页的图标作为真实子 View；其他页可以按需挂载，动画中禁止切页，左右滑触发停止后再切页。
- 正常桌面点击、长按、拖动和滑动要通过 touch slop 区分。编辑时移动格位、成功 drop 才提交 Room；空位放置/交换/取消分别测试。停止舞蹈后才能编辑布局。

### 6.3 正常态与动画态分离（核心数据不变量）

```kotlin
data class HomeAnchor(val itemId: String, val cx: Float, val cy: Float)
data class DanceSession(
    val layoutRevision: Long,
    val pageId: String,
    val anchors: List<HomeAnchor>,
    val participatingIds: List<String>,
    val ballItemId: String?
)
```

开始前从实际已布局的 View 读取中心及 transform identity，保存 session 快照；整个跳舞过程不写 Room。结束只还原同一 View 的变换；进程死亡后重启从正常布局读取，天然不可能把跳舞位置误保存。参与者和布局版本不一致时停止、重新绑定正常布局，而不是硬恢复失效坐标。Dock 及非参与者不改变位置。

## 7. 真实 IconView 与动画渲染（最重要的实现）

### 7.1 为什么用原生 View

每个 IconView 是真正绑定 `itemId`、`AppKey` 和启动回调的独立 View（例如 FrameLayout 内含 ImageView、TextView）；普通和舞蹈使用同一节点，硬件加速渲染其变换。禁止另建一个画着图标副本的 Canvas 覆盖桌面。Canvas 可用于非交互背景效果或纯数学调试，但不能替代真实桌面图标层。

WorkspaceViewGroup 直接容纳所有当前页图标，`clipChildren=false`、`clipToPadding=false`（根窗口仍按需要约束）；不要把图标分散到多个被剪裁的网格 cell 容器。通过自己的 onMeasure/onLayout 设置初始位置，动画期间不改变 LayoutParams，不在每帧 requestLayout。

```kotlin
class IconView(context: Context) : FrameLayout(context) {
    lateinit var itemId: String
        private set
    lateinit var appKey: AppKey
        private set
    // 实际实现创建 ImageView、TextView，并绑定内容及点击监听。
    // 设置 contentDescription；确保舞动中仍保持真实启动入口。
    fun bind(id: String, key: AppKey, label: String, onLaunch: (AppKey) -> Unit) {
        itemId = id
        appKey = key
        contentDescription = label
        isClickable = true
        isFocusable = true
        setOnClickListener { onLaunch(appKey) }
    }
}
```

### 7.2 每帧变换

核心引擎输出绝对中心位置（Workspace px）、rotationDegrees、scale、alpha；View 布局位置维持不变。使用整个 IconView 中心为 pivot；若标签隐藏导致图标视觉中心偏移，固定布局并统一以实际图标中心作为 pivot 和 anchor（不得一边用根中心一边用图像中心）。下面示例采用根 View 中心，实际实现须保持一致。

```kotlin
data class IconPose(val cx: Float, val cy: Float,
                    val rotationDeg: Float, val scale: Float, val alpha: Float)

fun applyPose(view: View, pose: IconPose) {
    val halfW = view.width * 0.5f
    val halfH = view.height * 0.5f
    view.pivotX = halfW
    view.pivotY = halfH
    view.translationX = pose.cx - (view.left + halfW)
    view.translationY = pose.cy - (view.top + halfH)
    view.rotation = pose.rotationDeg
    view.scaleX = pose.scale
    view.scaleY = pose.scale
    view.alpha = pose.alpha.coerceIn(0f, 1f)
}

fun restore(view: View) {
    view.translationX = 0f
    view.translationY = 0f
    view.rotation = 0f
    view.scaleX = 1f
    view.scaleY = 1f
    view.alpha = 1f
    view.translationZ = 0f
}
```

实际代码的 per-frame API 应使用预分配的 primitive arrays/PoseBuffer 避免频繁创建 IconPose 对象。`View` 层必须在主线程操作。开始前验证 `isLaidOut`、width/height 非零、View 当前 parent、图标数量和布局 revision。

如需让篮球球图标短时淡出，可用 alpha；低 alpha 图标必须同时退出点击命中及 accessibility 探索（不要只把 alpha 改为 0）。恢复时重设 interaction/accessibility flags。参与图标绘制顺序稳定，重叠时上层优先；可通过 child drawing order 或受控 z 值管理，结束恢复正常顺序。

## 8. 舞蹈引擎与动作数据

### 8.1 动作格式与原仓库调查

参考仓库：<https://github.com/paipiange/desktopdance>

已核对 README、`Sources/Choreo.swift` 开头、`motion/basketball-motion.json` 开头及 LICENSE。README 描述篮球动作为约 16.8 秒、420 帧、17 关节点，含篮球轨迹；实际 JSON 开头的关节点值为 `[x,y,confidence]`，篮球数组为四个数值。现有 AI 姿势 README 标为 99 个，但本规格没有逐个确认文件路径及数据协议。Agent 必须锁定源仓库 commit 并完整检查真实 schema、末尾时间、球字段、坐标原点和素材许可，不能凭 README 猜测后直接硬编码。`Choreo.swift` 已观察到只有 figure 模式启用的代码片段，其他模式是否实际由不同模块实现，需继续核对 Windows/Mac 源码，不假设全部模式都有实现。

内部标准格式（独立实现使用；下面为缩短的合法示意帧，不是完整动作）：

```json
{
  "schemaVersion": 1,
  "id": "original_demo",
  "name": "原创测试动作",
  "durationSec": 1.0,
  "coordinateSystem": "top_left_normalized",
  "loop": true,
  "frames": [
    {"t": 0.0, "joints": {"nose": [0.5, 0.2, 1.0], "root": [0.5, 0.55, 1.0]}},
    {"t": 1.0, "joints": {"nose": [0.5, 0.2, 1.0], "root": [0.5, 0.55, 1.0]}}
  ]
}
```

生产动作需要 `nose, neck, root, lsho, rsho, lelb, relb, lwri, rwri, lhip, rhip, lkne, rkne, lank, rank`，可选 `lear,rear` 和球轨迹。内部坐标左上为原点，y 向下；x/y 为归一化舞台坐标，不直接绑定手机屏幕尺寸。球定义为 `x,y,relativeRadius,visibility`，原仓库适配器需验证源字段含义后才映射。V1 使用自制 17 关节原创动作 fixture（正常静立、摆臂、下蹲、运球），不要把上面的两点样例当完整骨骼。

- 原仓库若使用 Vision 左下坐标，转换 `yAndroid=1-ySource`；以实际动作和可视化验算，不仅靠推断。
- 数据校验：schema 版本、数值 finite、时间严格递增、首帧 t=0、末帧不超过声明 duration、至少 2 帧、合理置信度及文件大小/帧数上限。建议导入限制 10 MiB、12000 帧、最长 300 秒。拒绝非法 JSON、NaN、重复时间、超限文件。
- 缺失或低置信度关节：优先相邻有效帧插值，最多有限时间窗口；长缺失时使用安全默认骨架或拒绝动作。不要让关节飞出画面。
- 内置素材记录来源、作者、许可证、原视频及衍生权限状态；数据导入后保存到 app 私有空间。V1.1 通过 SAF `ACTION_OPEN_DOCUMENT` 导入，不申请广泛文件读写权限。

### 8.2 数据采样与时间

```text
frameTimeNanos → 单调 elapsed → clipTime → 两帧索引 → 骨骼插值 → StageMapper → IconAssignment → PoseBuffer
```

`clipTime` 使用累计播放秒数而非帧数，增量为 `dt * userSpeed * tempoFactor`。暂停时间不计入；卡顿后可按单调时间跳到合理姿态，并在过大 dt 时限制物理平滑步长。固定 BPM 模式可用 120 BPM 做节奏参考；篮球原动作的参考 BPM 应配置为动作 metadata（若经源核验为 100 则使用 100），不要把所有舞蹈硬套同一基准。

对 `clipTime` 二分查找，或利用连续播放的游标定位相邻帧；插值 `a+(b-a)*u`。循环结束时需要起止姿态一致或 200–400ms 循环缝合过渡，避免闪跳。连续姿态变化的角度插值采用最短角差。

### 8.3 关节到图标：稳定分配算法

先选真实参与 itemId，按桌面格位稳定排序；预留球图标（篮球模式），其余为身体图标。按人体部位分配固定 slots，不要每帧重新随机打散或使用最近点重新匹配（会出现图标互换闪烁）。

骨段：肩/胸/髋、左右上臂、前臂、大腿、小腿；头部可使用鼻/耳/颈推断头中心。骨段点 `p=lerp(start,end,fraction)`，避免多个段端点重复。rotation 根据骨段 `atan2(dy,dx)` 计算，限制旋转幅度，使真实图标可识别；如果 `ImageView` 默认竖直轴，按基准角修正。图标大小由分配数量、屏幕舞台及最小可点击性共同决定。

| 身体图标数（不含球） | 分配规则 |
|---|---|
| 5–8 | 头 1、躯干 1–2、左右手/腿各 1，余量补躯干 |
| 9–15 | 头 1、躯干 2–3、双臂和双腿按对称分配，补关节 |
| 16–24 | 头 1–2、躯干 3–4、双臂及腿按骨段长度加密 |

必须严格满足：slots 数量 == 参与图标数；每个 itemId 最多一个 slot；无重复对象；左右分配尽可能平衡；余量可按固定顺序分配（largest remainder / 对称优先）。编写 5 到 24 的参数化测试。篮球图标不能同时出现在身体 slot；切换篮球角色只能在暂停或停止后重新分配。

### 8.4 舞台映射和碰撞

根据整个动作的稳定包围盒（包含球、人体移动范围和最大图标半径）求统一比例，而不是每帧根据身体宽度重新缩放，否则会产生呼吸式抖动。设可用舞台扣除图标安全边距后的尺寸为 W,H，动作坐标范围为 bw,bh，统一 `scale=min(W/bw,H/bh)*stageScale`，平移至舞台中心或底部略上。保留源动作宽高比；处理坐标尺度/视频 aspect metadata，防止归一化坐标在不同源宽高比下拉伸人体。

对球轨迹及夸张姿势同样约束。图标有旋转时，用旋转后的 AABB 或半对角线安全边距做 bounds 校验。不逐个 clamp 导致骨架变形；优先整体缩放或平移，再作最终安全保护。若舞台过小或人数过多，提示减少图标数量；不生成无限小的图标。未参与的图标仍在原位，优先选不与其重叠的舞台；无法避免时舞动项按可预期层级盖住闲置项但不得生成重复项。

## 9. 动画状态机、帧循环与点击命中

### 9.1 状态机

```text
IDLE → GATHERING → DANCING ↔ PAUSED
  ↑        ↓          ↓         ↓
  └──────────── RETURNING ──────┘
  任意状态遇到生命周期/布局失效/异常 → forceRestore() → IDLE
```

| 事件 | 行为 |
|---|---|
| Start | 只有 IDLE、已持有 HOME、已布局且足够图标时可开始；生成一次 Session |
| Gather | 约 650ms，smoothstep 插值，从原位到第一帧；支持随时停止 |
| Dance | 实时采样；所有图标实例不变 |
| Pause | 冻结当前 pose 和时间，停止 frame callback；继续时重设时钟基准 |
| Stop | 从当前 pose 快照平滑回 anchors，约 450ms；返回结束清零所有 transform |
| 再次 Stop / 错误 | 强制复位，幂等；清理 session、callback、临时标记 |
| 点击移动图标 | 确认有效 hit 后立即复位，再执行真实 App 启动 |
| 打开抽屉/编辑/切页 | 先复位；再执行用户动作 |
| 失去可见性/角色/屏幕关闭 | 停止并直接复位，不在后台持续动画 |

所有状态变更在主线程串行执行；使用 session generation/token 防止旧 callback 写入新 session。不要并发启动多个动画循环。

### 9.2 Choreographer 调度参考

```kotlin
class FrameScheduler(private val render: (Long) -> Unit) : Choreographer.FrameCallback {
    private val choreographer = Choreographer.getInstance() // 在主线程构造
    private var running = false
    fun start() {
        if (running) return
        running = true
        choreographer.postFrameCallback(this)
    }
    fun stop() {
        running = false
        choreographer.removeFrameCallback(this)
    }
    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        try {
            render(frameTimeNanos)
        } catch (e: Exception) {
            stop()
            // 实际工程回调 DanceController.forceRestore() 并记录非敏感错误。
            return
        }
        if (running) choreographer.postFrameCallback(this)
    }
}
```

实际实现需避免 render 内 stop 后立刻 start 导致重复 post：使用 generation 或 posted 标记，确保每代只有一个待执行 callback；异常分支必须真正调用复位。60Hz 设备每帧预算 16.67ms；高刷新率按实测刷新率或限制为约 60FPS（不使用固定帧数推进）。若启用省电档，可降低到 30FPS，保证时间推进一致。

### 9.3 点击命中与手势（重要验收）

- Android ViewGroup 默认对子 View 变换做触摸坐标处理；先依靠真实 View 的点击机制和标准 dispatchTouchEvent，使用 UIAutomator 实测变换后的图标点击正确。
- 自定义命中时在 Workspace 坐标系，先按绘制顺序逆序遍历候选 View；减去布局 left/top 后用 `view.matrix` 的逆矩阵映射到子 View 局部坐标（translation 已在矩阵中则不要再减一次）；处理父级 scroll/嵌套变换，检测局部边界。不可用原格位 Rect 判断移动图标，也不能对变换重复计入平移。
- `ACTION_DOWN` 记录命中的 itemId、时间和触点；`ACTION_UP` 仅在同一 item、移动小于 touch slop 且不是长按/滑动时启动；可在按住时短暂停住舞蹈，防止移动目标难点中。alpha 太低、被隐藏、已卸载图标不参与 hit。系统返回/导航手势保留。
- 停止按钮应在独立 UI 层优先接收事件，不参与图标编舞；焦点、TalkBack 标签仍是真实应用名。开启 TalkBack 时可推荐暂停动画或启动表演锁，不强制禁用正常桌面操作。
- 目标 hit area 尽量保留 48dp，极密舞蹈造成重叠时通过减少数量、暂停交互或显式表演锁解决，不用透明大范围点击区域吞掉其他图标。

## 10. 生命周期和故障恢复

- `HomeActivity.onResume`：重查角色与应用列表，确保默认桌面布局可见；不自动重新播放，除非未来用户明确配置且严格限于可见状态（V1 不做）。
- `onPause/onStop`：停止帧循环，直接复位，取消编辑/触控状态；关闭音频监听并释放资源。重新进入从 IDLE 开始。`onDestroy` 注销 callbacks/listeners。
- `onNewIntent`：处理重新按 Home 键，退出舞蹈、抽屉和编辑后显示首页或当前页（V1 选择首页）。使用 `OnBackPressedDispatcher`/系统兼容回调；正常 Home 的返回行为不得被实现为无限退出/重新启动循环。
- `onSizeChanged`、insets 更新、布局 revision 变化：先复位，重算格位和 stage；正在拖动时取消 drag。
- 低内存：清理 IconCache，关闭不必要动画；重绑图标只在空闲状态。
- 进程被杀/崩溃：动画本来就不写数据库；重启正常态，无需恢复日志。强制停止、设备锁屏和重启均测试。
- `forceRestore()` 用 finally 清空 session、移除 callback、清零参与 View transform/alpha/z、重设标签与交互、解除分页/编辑锁；可重复调用，无空指针崩溃。异常不得导致整桌面无法启动软件。
- 桌面不持有常驻前台服务；只在用户主动授权的音频采集功能中按系统规则临时运行服务。禁止后台耗电或开机自启动采集。

## 11. 音乐节奏同步（V1.1，非阻塞）

V1 使用固定节拍（默认 120 BPM）和手动速度，保证零权限可玩。V1.1 才增加用户可选“跟随手机音乐”。

Android 10+ `AudioPlaybackCaptureConfiguration` + `AudioRecord` 可捕获允许被捕获的同用户 Profile 媒体音频；需 `RECORD_AUDIO` 运行时权限及系统 `MediaProjectionManager.createScreenCaptureIntent()` 用户授权。不是所有播放器允许捕获，不得承诺所有 App、通话、DRM 音源都支持。不要绕过对方音频捕获政策。

流程：用户主动点击音乐同步 → 权限/MediaProjection 授权 → 成功后启动合法 foreground service（target 34+ 声明 `FOREGROUND_SERVICE` 和 `FOREGROUND_SERVICE_MEDIA_PROJECTION`，`foregroundServiceType="mediaProjection"`，及时调用 startForeground）→ 获取 projection、注册 Callback → 建立 AudioRecord → 实时 FFT → 将 TempoState 通过线程安全快照传给主线程。授权 token 不持久化、不复用失效授权；按目标系统版本检查 MediaProjection 生命周期限制。采集仅处理 PCM 音频，不能偷偷创建屏幕录像或保存音频文件。服务通知提供停止；权限撤回、用户结束 projection、桌面退出时释放 AudioRecord/projection/service。

算法建议：单声道 PCM 44.1/48kHz（按设备能力），Hann 窗 1024/2048 点，50% overlap，低频能量与 spectral flux 检测节拍，最近 8–16 秒自相关/峰值间距估算 70–180 BPM（处理 half/double tempo），指数平滑和置信度，低信号 3–5 秒退回固定 BPM。节奏因子 clamp 0.75–1.4，再乘用户速度。音频线程只更新数值，绝不直接修改 View。

如系统捕获失败，显示“当前音乐无法捕获，使用固定节拍”，继续跳舞；不强制打开麦克风替代。V1.1 可加入本地音乐播放，但需要对用户选择音频及播放权利单独处理。

## 12. 设置项与动作库

- 动作库：内置授权或原创篮球、站姿/摆姿、自由舞动；每个卡片显示名称、时长、图标数量需求、来源。99 个姿势须确认完整数据、授权、映射后才开放，不用空卡片假装有素材。
- 动作切换：V1 默认停止后更换并重新开始；后续可做两动作间 300ms crossfade，重建 slot 时保证 itemId 对应稳定。
- 图标数量：5–24（篮球至少 6），可选择参与的当前页真实入口。用户调少时停止并重新开始，避免中途重新绑定闪烁。选择篮球应从参与项选择，默认末位。
- 速度 0.5–2.0x；舞台比例 40–85%；BPM 60–180；显示标签、减少动效、表演锁。速度允许即时修改并平滑更新，其他布局参数默认下次启动生效。
- 全部设置使用 DataStore，校验范围、默认值和旧版本兼容。设置页可访问系统 HOME 设置和许可证。不要提供“自动授权”或静默开机舞蹈。

## 13. 桌面可用性后续增强（V1.2+）

V1 不做文件夹、小组件、其他 Profile、复杂主题与 OEM 手势深度整合。应提供明确限制，避免被误认为完整替代厂商 Launcher。后续逐项：

1. 文件夹：Room 新 container/FOLDER 模型，文件夹图标不是实际单 App 入口，默认不参加舞蹈。
2. App Widgets：AppWidgetHost/AppWidgetManager，处理绑定/配置授权和 ID 回收，Widget 不加入骨骼编舞。
3. Pin shortcut / pin widget：按 `LauncherApps.PinItemRequest` 处理相应 intent，检查请求有效性并让用户确认，再接受；处理可用空位及失败。
4. 工作资料/私密空间：支持 profile 生命周期、badge、锁定/解锁与系统隐私要求，不能泄露隐藏应用；V1 仅当前用户。
5. 图标包、个性化动画、视频提取骨骼及分享：独立模块，不改变 Launcher 核心架构。视频提取可选 MediaPipe Pose Landmarker（版本与许可证另核），经 33 点→内部 17 点映射及置信度处理，用户导入合法素材。MP4 导出单独渲染，不代表桌面跳舞实现。
6. 系统最近任务/手势动画：第三方 Launcher 不能假设具有 OEM/系统 Launcher 的特权，不伪造 Quickstep 或访问隐藏 API；某些 OEM 手势体验可能受限。

## 14. 性能与电量要求（目标，必须实测）

| 指标 | V1 目标 |
|---|---|
| 参与图标 | 12–24 个，至少 5 个简化模式 |
| 60Hz 设备帧率 | 目标 60 FPS，实测连续 60 秒平均 ≥55 FPS，记录 P95 frame time 与 jank |
| 稳态分配 | 编舞核心尽量零每帧对象分配，无图标解码、JSON 解析、磁盘 IO |
| 启动 | 中端测试机冷启动到可交互桌面目标 ≤2 秒（注明设备/应用数） |
| 内存 | 参考目标 PSS ≤150 MiB（24 图标舞动，实际测量并报告） |
| 停止响应 | 点击停止在下一可用帧响应；正常复位约 450ms；强制复位立即完成 |
| 后台 | 零舞蹈 frame callback；无音频采集时无前台服务 |
| 稳定性 | 100 次开始/停止、10 分钟连续舞动不崩溃、不明显增长内存 |

用 Android Studio Profiler、Perfetto/frame metrics、`adb shell dumpsys meminfo <package>`、`adb shell dumpsys gfxinfo <package> framestats` 检测，注明真实设备及版本。指标未达成记录原因，不能写成“已达到”。先优化图标缓存、稳定 View、每帧数组复用及布局重绘，再考虑更复杂渲染。尊重系统降低动画/省电设置；不靠 wake lock 保持持续动画。

## 15. 权限、隐私与安全

V1 不需要 INTERNET、SYSTEM_ALERT_WINDOW、AccessibilityService、MANAGE_EXTERNAL_STORAGE、RECORD_AUDIO、MediaProjection 或 QUERY_ALL_PACKAGES 权限。HOME 角色由系统用户授权，不等价于 root。有限 `<queries>` 配合 LauncherApps 是合理起点；按实际 ROM 和渠道要求验证可见范围，不盲目扩大权限。

V1.1 音频权限在用户操作时才动态请求，不在启动时索要；没有音频权限可使用全部核心桌面功能。应用名称、列表、使用情况、动作文件均仅保存在本地；不做广告 SDK、遥测、行为统计。分享日志需用户主动操作并去掉包列表及身份信息。导入文件严格限制大小，不执行其中代码，不支持远程脚本；素材及设置失败不得破坏正常桌面。发布前检查合并后的 manifest，确保第三方依赖没有偷偷增加不需要的权限。

## 16. 测试矩阵与验收标准

### 16.1 单元测试

- MotionClip parser：正常/缺关节/重复时间/超大文件/非法数据/球字段/循环边界。
- MotionSampler：0、帧间、最后一帧、循环、暂停恢复、速度变化、30/60/120Hz 的同时间姿态一致。
- StageMapper：横竖屏、宽高比、极端坐标、旋转边界、图标安全边距。
- IconAssignment：5–24 数量（篮球至少 6）；唯一 itemId、球不重复、分配稳定、骨段退化。
- 状态机：Start spam、Stop spam、暂停再停止、Gather 中停止、Returning 中点击、异常、旧 session callback。
- Room：初始化只一次、拖动事务、格位冲突、分页迁移、卸载处理、进程重建后布局一致、schema migration。

### 16.2 Instrumentation/UI 测试

| 编号 | 测试操作 | 通过标准 |
|---|---|---|
| H01 | 安装 → 拒绝默认桌面 | 不劫持，能正常退出、再次授权 |
| H02 | 系统授权 HOME → 按 Home | 进入 MobileDance 的真实 HomeActivity |
| H03 | 抽屉搜索并点击实际应用 | 启动正确的真实 Activity |
| H04 | 拖动应用、换页、杀进程重进 | 用户布局完整保留 |
| D01 | 记录当前页 View 实例及布局 → Start | 同一 View 移动，无第二份复制图标、无 overlay window |
| D02 | 打篮球连续 60 秒 | 关节动作自然、球图标不重复、舞台不越界 |
| D03 | 暂停、继续、停止 | 不跳帧重置；所有初始位置/缩放/旋转/alpha 恢复 |
| D04 | 点击已离开原格位的图标 | 正确 App 被启动；原空格不误启动 |
| D05 | 点击上层重叠图标 | 命中符合绘制顺序，表演锁时不启动 |
| D06 | 跳舞中锁屏/切 App/按 Home/旋转/重建 | 回桌面时正常布局可操作，没有孤儿动画 |
| D07 | 跳舞中卸载参与应用 | 安全停止并更新应用列表，其他格位不乱 |
| D08 | 100 次开始停止/10 分钟循环 | 无崩溃、重复 callback、明显泄漏 |
| D09 | 参与不足、无动作素材、损坏 JSON | 提示或退回原创安全动作，不崩溃 |
| D10 | 固定非参与图标及 Dock | 不移动、不产生副本，停止后数据未改写 |
| H05 | 换回原厂桌面 | 系统原桌面可用、原布局未被改动 |
| A01 | V1.1 拒绝/撤销内录或音源禁止 | 退回固定 BPM，无后台采集残留 |

D01 建议 debug instrumentation 记录 `System.identityHashCode(view)` + itemId，核对开始/结束相同；Room 导出正常布局的有序快照/hash，跳舞前后一致（包变化时按测试预期例外）。应用启动测试可用自建测试 fixture Activity 或设备上已安装可启动 App，不能只显示 Toast 作为“启动成功”。

### 16.3 设备矩阵

- 模拟器 Android 10/11、Android 12/13、Android 14/15、当前稳定最新 Android（记录实际版本）；API 29 以上至少一台真机。
- 优先 Pixel/AOSP，随后小米/HyperOS、OPPO/ColorOS、vivo/OriginOS、三星/One UI；华为需区分仍兼容 Android APK 的系统和不兼容 Android APK 的 HarmonyOS NEXT 类系统，不承诺后者。
- 小屏/大屏、60Hz/高刷、三键/手势导航、系统字体放大、TalkBack、深色模式、无壁纸或动态壁纸。
- ROM 默认 HOME 选择、手势导航及最近任务体验可能不同，记录实际限制。禁止把模拟器测试结果当作所有手机兼容证据。

## 17. 原项目迁移与许可证（发布前阻断项）

原项目为 <https://github.com/paipiange/desktopdance>，衍生自 <https://github.com/jiafufang63-cpu/DesktopDance>，仓库 LICENSE 明示 PolyForm Noncommercial 1.0.0（非商业许可），版权归属原作者。并非 MIT/Apache-2.0 等允许通常商业利用的开源许可证。

**路线 A：独立实现（默认建议，便于未来商业化）**

从本规格描述的功能需求出发，用 Android 公共 API、独立实现的骨骼算法与原创/获得合法商业授权的动作数据，建立新代码库。不要把原 Swift/C# 逐行翻译，不复制受限 JSON、姿势缩略图、UI 美术或其他受限素材。保留独立开发记录、资产来源及第三方许可证。只有真正独立实现且权利可控的代码才由作者决定 MIT 等许可；不因此获得其他人素材权利。不能保证绝对无知识产权风险，正式商业发布需进一步审查。

**路线 B：非商业衍生（获得确认后）**

若明确仅用于非商业项目，可以按原许可允许范围移植代码与受其许可覆盖的数据。保留 LICENSE 全文/必要通知及原作者署名，记录上游 commit 与修改说明；不能仅因跨语言重写就把原项目改为 MIT，不能默认接入广告、付费功能或商业推广。单独确认原视频、动作 JSON、姿势缩略图和其他第三方素材的许可，不因项目声明非商业许可就假设其有权再授权所有素材。商业使用前取得适当商业授权。

迁移清单：

| 原资源 | 目标 |
|---|---|
| motion/basketball-motion.json | 仅授权路线 B 下检查并导入适配器，路线 A 使用自制动作 |
| Sources/Choreo.swift | 理解功能边界；路线 B 可依法移植，路线 A 仅按独立需求实现 |
| AI 姿势数据/缩略图 | 实际扫描文件树和来源后决定，未确认不打包 |
| macOS/Windows 的系统图标读取、音频、覆盖层 | Android 重新实现，不照搬 |

在 `docs/ASSET_PROVENANCE.md` 为每个资产记录 source URL、commit/hash、作者、许可证、用途（商业/非商业/未确认）、检查日期。未确认素材不能进入 release。若许可证路线未确定，先只交付独立代码和原创 fixtures。

## 18. 开发阶段、构建命令及交付

### M0 — 工程环境

创建 Kotlin Android 工程、Gradle Wrapper 和 `dance-core`。根据实际 SDK 选择 AGP/JDK/Kotlin 稳定兼容组合，锁定版本，不使用动态 `+`。记录 Gradle/JDK/SDK 版本及安装依赖方式。先让空工程编译，加入 CI（无签名 secret 的 debug build）。

### M1 — 真正的桌面（必须先验收）

实现 SetupActivity、HOME role、HomeActivity、应用读取/启动、Workspace、Dock、Drawer、初次布局、拖动和切页、Room。真机/模拟器验证按 Home 进入、点击能开 App、切回原桌面。没有通过则不进入动画阶段。

### M2 — 独立骨骼引擎

实现内部 JSON、原创动作 fixture、插值、稳定 slot 分配、StageMapper、纯 JVM 测试。可以先用调试图查看关节是否合理，但不能作为最终产品。确认源素材许可后再决定是否写原仓库适配器。

### M3 — 真实图标跳舞

实现真实 View 变换、状态机、FrameScheduler、聚合/跳舞/暂停/返回、可点击移动图标、退出/异常恢复。执行 D01–D10，尤其检查同一 View 实例和 Room 不变量。

### M4 — 产品化

完善设置、动作选择、数量/速度/舞台、低图标数量策略、系统壁纸、可访问性、OEM 兼容提示、错误提示、性能优化。完成隐私与许可证检查，生成可安装 APK，记录实测结果。

### M5 — 可选 V1.1

音乐节奏、授权后动作库、SAF 导入；任何权限拒绝都不影响核心桌面。V1.2 才扩展 widgets、文件夹等，不拖延 M4。

### 构建与测试参考（Windows 优先）

```powershell
# 项目根目录；确保 JAVA_HOME 和 Android SDK 正确
.\gradlew.bat --version
.\gradlew.bat :dance-core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb devices
adb install -r app\build\outputs\apk\debug\app-debug.apk
# 使用 UI 手动授权默认桌面，不依赖 adb 自动赋权
.\gradlew.bat :app:connectedDebugAndroidTest
```

Linux/macOS 使用 `./gradlew` 和 POSIX 路径。CI 建议运行纯 JVM 测试、lint、assembleDebug；需要设备的测试单独运行。Release 使用用户自己的签名配置，keystore/密码不得提交仓库，不能声称 debug APK 是签名发布版。

### 最终交付件

- 可运行源码和完整 Gradle 工程；`app-debug.apk`（可安装测试，未签正式 release 时明确区分）。
- 中文 README：功能、真机演示、安装、设置为默认桌面、如何停止、切回原桌面、兼容限制、隐私、许可。
- `docs/ARCHITECTURE.md`：真实 View 渲染、状态机、数据库及动作格式；`docs/TEST_REPORT.md`：实际执行命令、设备/API、通过/失败/未测、性能数据；`docs/ASSET_PROVENANCE.md`。
- 至少一段真实设备/模拟器连续演示（明确注明设备类型）：按系统 Home → 图标跳舞 → 点击舞动图标打开应用 → 返回 → 停止 → 正常桌面。不以概念视频代替证据。
- 建议 Git tag `v0.1.0` 为首个核心 APK；是否创建/推送远程仓库由用户明确授权。

### Done 的硬性定义

只有满足以下全部条件才能宣布 V1 完成：默认 HOME 可选且系统 Home 键进入真实桌面；至少 6 个真实图标完成篮球动作；图标移动时无副本且至少能正确点击启动；停止后原始布局一致；退出/崩溃重启后正常桌面可用；未使用不必要的特权权限；构建和关键测试有实际证据；许可证和素材检查完成。任何未满足项必须写入测试报告。

## 19. 参考与核实范围

官方文档（查询日期 2026-12-07；实施时再次核实目标 SDK 及发布政策）：

- Android RoleManager: https://developer.android.com/reference/android/app/role/RoleManager
- Android Intent: https://developer.android.com/reference/android/content/Intent
- LauncherApps: https://developer.android.com/reference/android/content/pm/LauncherApps
- Package visibility: https://developer.android.com/training/package-visibility/declaring
- Settings / ACTION_HOME_SETTINGS: https://developer.android.com/reference/android/provider/Settings
- Choreographer: https://developer.android.com/reference/android/view/Choreographer
- Custom View accessibility: https://developer.android.com/guide/topics/ui/accessibility/views/custom-views
- Capture video and audio playback: https://developer.android.com/media/platform/av-capture
- Foreground service type requirements: https://developer.android.com/about/versions/14/changes/fgs-types-required
- Launcher pin item requests: https://developer.android.com/reference/android/content/pm/LauncherApps.PinItemRequest
- AppWidgetHost: https://developer.android.com/reference/android/appwidget/AppWidgetHost
- 原仓库 README: https://github.com/paipiange/desktopdance/blob/main/README.md
- 原仓库编舞源码: https://github.com/paipiange/desktopdance/blob/main/Sources/Choreo.swift
- 原仓库篮球数据: https://github.com/paipiange/desktopdance/blob/main/motion/basketball-motion.json
- 原仓库许可证: https://github.com/paipiange/desktopdance/blob/main/LICENSE
- PolyForm Noncommercial 1.0.0: https://polyformproject.org/licenses/noncommercial/1.0.0/

本文为工程规格与代码示意，不是已完成的 Android 工程。未进行实际编译、真机测试、完整资产审计或商业授权确认。对原项目的调查限于已读取的 README、许可证和部分代码/数据；需要执行 Agent 按上述流程进一步检查。技术栈、首版范围及默认独立实现路线为设计建议，用户可以在开工前修改。
