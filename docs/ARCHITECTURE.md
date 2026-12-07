# 架构说明（ARCHITECTURE）

MobileDance 是一个 Android 桌面（HOME）应用：真实图标组成的人形按原创动作数据跳舞，跳完复位；跳舞期间图标始终是真实应用入口。

## 总览

```
┌─────────────────────────── app (Android) ───────────────────────────┐
│ HomeActivity                                                          │
│  ├─ TopBarView      顶栏：时钟 / 应用（抽屉）/ 开始跳舞 / 停止 / 设置   │
│  ├─ WorkspacePagerView  桌面页面（横向翻页，当前页=舞台）              │
│  │    └─ WorkspacePageView × N                                        │
│  │         └─ IconView × M（真实图标，唯一实例，双状态复用）           │
│  ├─ DockView        底部 Dock                                          │
│  ├─ DrawerView      抽屉（全部应用）                                    │
│  └─ DragController  拖拽（工作区/Dock/抽屉/页面间）                     │
│                                                                        │
│  HomeController      总控：构建视图、渲染、启动 App、绑定舞蹈控制器     │
│  DanceController     舞蹈状态机 + 逐帧渲染（Choreographer）             │
│  └─ dance-core（JVM 纯模块，无 Android 依赖，可独立单测）              │
└──────────────────────────────────────────────────────────────────────┘
        │ Room(布局)  DataStore(设置)  LauncherApps(应用列表/点击)
```

## 模块：dance-core（纯 JVM 舞蹈引擎）

依赖链：`MotionParser → MotionSampler → IconAssignment → StageMapper → DanceEngine`

- **MotionParser**：解析动作 JSON（schema v1），严格校验：17 关节点齐全、坐标 `top_left_normalized` 在 [0,1]、帧数 ≥ 2、时长 > 0、球轨迹字段合法。任何异常 → `MotionParseException`。
- **MotionSampler**：按时刻 t 取姿态；循环动作 t 取模（首尾姿态一致保证无缝），非循环钳制在末帧；缺失关节回退到最近前帧（零分配）。
- **IconAssignment**：把 5–24 个图标稳定地映射到关节点槽位：先保证头、躯干，再平衡分配四肢，多余图标补到躯干附近；确定性、无重复。
- **StageMapper**：舞台尺寸 + 图标尺寸 → 统一缩放（保持动作宽高比、所有姿态含球轨迹都在舞台内），保证图标可点击的最小缩放下限。
- **TempoMath**：`tempoFactor = 固定BPM / 参考120BPM`，钳制 [0.75, 1.4]。
- **DanceEngine**：持有采样器、槽位计划、舞台映射；每帧输出 `PoseBuffer`（关节位置、旋转 ±75°、缩放、透明度、球位置/自旋），帧内零分配，纯确定性。

58 个单元测试覆盖：解析校验、循环采样、槽位分配边界（4/25 拒绝）、舞台边界、角度钳制、球自旋、确定性等。

## 动作素材（124 个，全部原创参数化生成）

`tools/generate_motions.py`（MIT）生成 `app/src/main/assets/motions/`（素材本身为 CC BY 4.0 署名许可）：

- **4 个基础动作**：idle 静立呼吸 / wave 摆臂挥手 / squat 深蹲律动 / basketball 篮球运球（8s 含球，目录第一位）。
- **120 个姿势** `pose_001..pose_120`：16 个舞步家族（摇摆/挥手/弹跳/深蹲/出拳/举手/扭腰/画圈胯/点步/点头/振翅/划船/开合跳/擦玻璃/骑马/手势舞）× 7 个种子变体 + 8 个球类技巧（高低/左右/变速运球、抛接、绕腰转球），球类均匀穿插。
- 全部 120 BPM 参考节拍、15fps；**所有驱动波形为整周期正弦 → 循环首尾姿态一致（无缝缝合）**；球类动作的拍球/抛球/绕圈周期均整除时长。
- 生成器内置校验（与 MotionParser 规则对齐：17 关节、坐标范围、时间严格递增、球字段、首末帧缝合），校验失败即抛错。
- **`motions/index.json` 目录**：{id, name, hasBall, durationSec} 列表，供设置页渲染选择列表与自动连播的播放顺序（球类动作均匀穿插，避免连播单调）。

## 模块：舞蹈控制（DanceController）

状态机：`IDLE → GATHERING → DANCING ⇄ PAUSED → RETURNING → IDLE`

- **IDLE**：正常桌面。顶栏「开始跳舞」→ start()。
- **GATHERING（650ms）**：采集当前页图标（按 cell 排序，数量 = 设置值，下限 6/5），建立会话：每个图标记录锚点（视图 left/top + 图标图片中心偏移），从当前位置 smoothstep 插值到人形姿态。
- **DANCING**：`clipTime += dt × speed × tempoFactor`，采样姿态写入 PoseBuffer；球（=匹配 ballItemId 的图标，缺省取最后一个）自旋前进并随球轨迹移动。暂停 ⇄ 继续；变速循环 0.5×–2.0×（立即生效并持久化）。
- **自动连播 + 下一个**：playlist = 目录顺序 id；当前剪辑播完自动 `advanceToNextClip`（跳过加载失败的，绕圈）；顶栏「下一个」走 `nextClip()` 手动切（单曲模式按目录顺序、连播模式提前换曲），换曲重采样目标（morph 0.6s），新动作 id 经 `onMotionPersist` 持久化。
- **姿势预览**：每帧回调 `onPreviewFrame(clip, clipTime)`；`MotionPreviewView` 用 MotionSampler 采样到复用 SkeletonPose 画火柴人（17 关节连线 + 球轨迹），零逐帧分配。
- **RETURNING（450ms）**：smoothstep 回锚点姿态 → 复位所有变换 → IDLE。
- **强制复位**：页面切换、抽屉展开、生命周期 onPause、结构变化（图标增删/重排）、渲染异常 → forceRestore()（幂等，变换清零，交互锁解除）。
- **包变更监听**：HomeActivity 动态注册 `ACTION_PACKAGE_REMOVED/ADDED/CHANGED`（RECEIVER_NOT_EXPORTED）。卸载应用时舞蹈安全停止（forceRestore）、移除该应用全部布局项并刷新应用列表（D07）；安装/变更时刷新目录。

关键实现：

- **同一 IconView 实例**同时服务正常态与跳舞态——靠 `(itemId, AppKey)` 身份绑定，绝不复制图标；跳舞 = 逐帧修改 translationX/Y、rotation、scaleX/Y、alpha，不改变 View 层级与点击语义。
- **变换枢轴 = 图标图片中心**（`pivotX/Y = imageCenterOffset`），与锚点统一，旋转/缩放围绕图片中心。
- **点击命中**：变换走标准 View 矩阵，`dispatchTouchEvent` 命中测试天然正确；点击时先用 `transformedBoundsInWindow()` 抓取屏幕位置，再复位，然后以该位置启动对应 App（视觉连续）。
- **帧调度（FrameScheduler）**：Choreographer.FrameCallback + generation 计数，保证每代至多一个待执行回调（stop/start/暂停不会堆积）；渲染异常 → stop + 上报 → forceRestore。
- **设置热更新**：每帧从 `settingsProvider()` 读最新设置（速度/降帧/BPM），DataStore 外部改动在下一帧即生效。
- **低功耗模式（reduceMotion）**：30fps（frameIntervalNanos）。

## 模块：桌面（Home）

- **真实 HOME**：`HomeRoleController` 用 RoleManager 请求/校验 ROLE_HOME（首启引导 SetupActivity），失败回退 `Settings.ACTION_HOME_SETTINGS`。
- **应用数据**：`AndroidAppRepository`（LauncherApps.getActivityList + 包事件回调实现增删自动刷新；`AppCatalog.packageTimes` 在 IO 线程采集各包 lastUpdateTime 快照，供主线程零 Binder 调用地检测应用更新）+ 应用启动（startActivity 到目标 Activity，失败回退 launchIntent）、图标缓存（IconCache 位图缓存，键含包 lastUpdateTime，提供 `evictPackage()`）。
- **图标刷新**：双层缓存失效（IconCache 位图层 + HomeController Drawable 层）——包更新时间变化即作废重载，逐 key 印章丢弃过期在途加载；进程死亡错过的卸载广播由目录校对时的悬空 AppKey 修剪兜底；抽屉「刷新」按钮一键全量重载。
- **布局持久化**：Room（`LauncherDatabase`）：页面、单元格（packageName/activityName/label/坐标）、Dock、抽屉隐藏项；`LayoutRepository` 统一读写。
- **拖拽**：DragHost 抽象（页面/Dock/抽屉各自实现），DragController 统一处理拖动影子、目标判定、落位回写与持久化。
- **设置**：DataStore Preferences（`SettingsRepository`）——动作 id、自动连播、速度、舞台大小、图标数、BPM、显示标签、性能锁、低功耗。动作选择为下拉列表（ListPopupWindow，自动连播 + 124 动作，带时长/含球标注）。
- **在线更新**（`UpdateManager`）：查 GitHub Releases API（`releases/latest`）拿最新 tag 与 APK 资产，版本按三段数字比较（tag 去 v 前缀）；下载到 `cache/updates/`（同 tag 同字节数复用），FileProvider 授权后拉起系统安装器（`REQUEST_INSTALL_PACKAGES`）。设置页「关于与更新」显示当前版本（PackageManager 读 versionName）与仓库地址。

## 关键设计取舍

1. **舞台 = 工作区翻页器区域**：顶栏与 Dock 是独立 View，不在舞台内，天然避开状态栏/手势区，无需额外边距计算。
2. **姿态坐标 = 页面坐标**：跳舞锁定（danceLocked）时当前页 left==0，坐标稳定；锁住页面切换与拖拽（`interactionBlocked`）。
3. **球 = 最后一个参与者图标**：不新增假图标；球透明度过低时不可点击（防止误触）。
4. **性能锁（performanceLock）**：开启后跳舞期间禁用拖拽/页面切换，减少状态变化面。
5. **动画完全本地**：动作 JSON 打包进 assets，无网络、无权限（V1）。

## 测试策略

- dance-core 全逻辑单测（58 例），JVM 直跑，零模拟器依赖。
- Android 侧行为在 MuMu 模拟器（Android 15）人工验证，见 `docs/TEST_REPORT.md`。
- 已知问题：Windows 非 ASCII 项目路径下 Gradle test worker 缺陷（ClassNotFoundException），本仓库用 `testJvm`（JUnitCore JavaExec）替代执行，见 `dance-core/build.gradle.kts`。
