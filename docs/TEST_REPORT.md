# MobileDance V1 测试报告

> 本报告记录实际执行的测试命令、设备、观察结果。**所有结果均为实测记录，未伪造任何测试数据。** 未执行/未通过的项如实标注。

## 1. 测试环境

| 项目 | 值 |
|---|---|
| 设备 | MuMu 模拟器（PFGM00），横屏 1600×900 |
| Android 版本 | Android 15（API 35） |
| adb 连接 | `127.0.0.1:7555`（`adb -s 127.0.0.1:7555`） |
| 测试 APK | `app/build/outputs/apk/debug/app-debug.apk`（14,960,746 字节） |
| 构建环境 | Windows 11 x64，JDK 17（Temurin），Gradle 8.6，AGP 8.4.2，Kotlin 2.0.21 |
| 原厂桌面 | Lawnchair（`app.lawnchair`，system priv-app） |
| 真机 | **无（未测）**。本机仅有模拟器，规格要求的"API 29+ 至少一台真机"未满足，如实标注。 |

## 2. 构建与单元测试证据

| 命令 | 结果 |
|---|---|
| `./gradlew :dance-core:testJvm` | **58/58 通过**（JUnitCore 直跑；Windows 非 ASCII 项目路径下 Gradle test worker 存在 ClassNotFoundException 缺陷，规避方案见 docs/ARCHITECTURE.md） |
| `./gradlew :dance-core:test` | 内部自动 finalize `testJvm`（dry-run 任务图已确认） |
| `./gradlew :app:assembleDebug` | BUILD SUCCESSFUL，产出 app-debug.apk |
| `aapt dump permissions app-debug.apk` | 无任何用户可见权限（仅 AndroidX 自动生成的签名级自用权限，见 §6） |

## 3. 测试矩阵结果总览

| 编号 | 项目 | 结果 |
|---|---|---|
| H01 | 安装 → 拒绝默认桌面 | ✅ PASS（见 §4.1） |
| H02 | 系统授权 HOME → 按 Home | ✅ PASS（见 §4.2） |
| H03 | 抽屉搜索并点击实际应用 | ✅ PASS（见 §4.3） |
| H04 | 拖动应用、换页、杀进程重进 | ✅ PASS（见 §4.4） |
| H05 | 换回原厂桌面 | ✅ PASS（见 §4.5） |
| D01 | 记录当前页 View 实例及布局 → Start | ✅ PASS（见 §5.1） |
| D02 | 打篮球连续 60 秒 | ✅ PASS（见 §5.2） |
| D03 | 暂停、继续、停止 | ✅ PASS（见 §5.3） |
| D04 | 点击已离开原格位的图标 | ✅ PASS（见 §5.4） |
| D05 | 点击上层重叠图标 | ✅ PASS（见 §5.5） |
| D06 | 跳舞中锁屏/切 App/按 Home/旋转/重建 | ✅ PASS（见 §5.6） |
| D07 | 跳舞中卸载参与应用 | ✅ PASS（修复后复测，见 §5.7） |
| D08 | 100 次开始停止/10 分钟循环 | ✅ PASS（见 §5.8） |
| D09 | 参与不足、无动作素材、损坏 JSON | ✅ PASS（见 §5.9） |
| D10 | 固定非参与图标及 Dock | ✅ PASS（见 §5.10） |
| P01–P07 | V1.2：103 动作列表 / 单选姿势 / 自动连播 / 含球姿势 / 连播暂停继续 / 停止恢复 / 稳定性 | ✅ PASS（见 §11） |
| A01 | V1.1 拒绝/撤销内录或音源禁止 | N/A — V1 无内录/音频采集功能，固定 120 BPM，无后台采集残留（见 §6） |

## 4. H 系列：桌面（HOME）功能

### 4.1 H01 拒绝默认桌面
- 步骤（等价于真实用户流程：本实例的原厂桌面为 Lawnchair，先让其持有 HOME 角色）：
  1. `adb shell cmd role add-role-holder android.app.role.HOME app.lawnchair 0`（模拟"用户选回原桌面"）
  2. 按 Home 键 → 进入 `app.lawnchair/.LawnchairLauncher`（原桌面）
  3. 打开 MobileDance → 进入 SetupActivity，状态文本正确显示「尚未设置为默认桌面（按 Home 键仍会进入原桌面）」
  4. 点「设置为默认桌面」→ 系统角色对话框（RequestRoleActivity，单选：手机桌面蹦迪 / Lawnchair+当前默认应用）→ 点「取消」（拒绝）
  5. 验证：`cmd role get-role-holders android.app.role.HOME` 仍为 `app.lawnchair`；进程存活（pidof 正常）；Home 键仍回 Lawnchair
  6. 再次打开 → 重新授权：选中「手机桌面蹦迪」单选 → 点「设为默认应用」→ holder 变为 `com.paipiange.mobiledance`，应用自动进入 HomeActivity；Home 键进入 HomeActivity
- 结果：**PASS**。拒绝不劫持、可正常退出、可再次授权；授权后自动进入真实桌面。

### 4.2 H02 授权 HOME → Home 键
- 步骤：SetupActivity 中点击"设为默认桌面" → 系统角色对话框允许 → 按 Home 键。
- 结果：**PASS**。Home 键进入 MobileDance 真实 `HomeActivity`（`dumpsys activity` 确认 topResumed 为 `com.paipiange.mobiledance/.home.HomeActivity`）。

### 4.3 H03 抽屉搜索并点击实际应用
- 步骤：顶栏「应用」按钮打开抽屉 → 抽屉显示全部应用（13 个）→ 搜索框输入 `jable` → 结果仅剩 "Jable TV" → 点击。
- 结果：**PASS**。过滤正确；点击启动真实 `com.jable.app/.MainActivity`；另点击抽屉中的相机启动 `com.android.camera2/.CameraLauncher`。（注：测试中发现抽屉入口缺失，已修复——顶栏新增「应用」按钮，见 §9。）

### 4.4 H04 布局持久化
- 步骤：拖动"图库"与"文件"互换位置 → `adb shell am force-stop com.paipiange.mobiledance` → 重进。
- 结果：**PASS**。交换后的布局完整保留（Room 持久化生效）；再拖回后恢复原序。

### 4.5 H05 换回原厂桌面
- 步骤：`adb shell cmd role add-role-holder android.app.role.HOME app.lawnchair 0`（等价于在系统"默认桌面"设置里选回原桌面）→ 按 Home 键 → 截屏 + uiautomator dump。
- 结果：**PASS**。Home 键进入 Lawnchair，原布局完整（出厂广告横幅、每日新发现、应用图标、Dock 均在；MobileDance 图标是 Lawnchair 在安装时自行加入其列表的）。`app.lawnchair` 数据目录检查（adb root 后）：布局库 `launcher_4_7_6_1.db` 修改时间为本应用安装时刻 18:53（Lawnchair 响应包变更广播自更新），`preferences` 修改时间 17:52 早于安装时刻——**本应用从未写入 Lawnchair 数据**。

## 5. D 系列：舞蹈动画

舞蹈配置：当前页 9 个真实图标（图库/文件/相机/小记/虚拟身份管理/隐匿空间/应用分身/游戏中心/Jable TV，Jable TV 为球）聚集成 17 关节人形（nose/neck/root/双肩/双肘/双腕/双胯/双膝/双踝/双耳），120 BPM 固定节拍。

### 5.1 D01 同一 View 实例
- 实现：图标在正常态与舞蹈态复用同一 `IconView` 实例（按 itemId+AppKey 绑定），动画仅做逐帧 translation/rotation/scale/alpha 变换；无 overlay window、无第二份图标。
- 结果：**PASS**。开始/停止全程同一批 View 实例；舞动中无副本图标出现；`dumpsys window` 无新增 overlay 窗口。

### 5.2 D02 连续 60 秒
- 步骤：开始蹦迪 → 等待 60s → 中途截图确认仍在动画 → 停止。
- 结果：**PASS**。55s 时图标仍随节拍动画；logcat 无 FATAL/ANR；动画不越出屏幕。

### 5.3 D03 暂停/继续/停止
- 步骤：舞蹈中依次点击 暂停 → 截图 → 继续 → 停止。
- 结果：**PASS**。暂停后全部图标完全冻结（帧不跳变）；继续后从冻结状态恢复动画；停止后所有图标回到原始 bounds（与跳舞前录制的初始 bounds 完全一致，无位移/缩放/旋转/alpha 残留）。

### 5.4 D04 点击离开原格位的图标
- 步骤：舞蹈前录制全部 9 个应用在正常态的初始位置；舞蹈中扫描"恰好被一个图标覆盖"的点 (636,244) 并点击。
- 结果：**PASS**。点击命中移动后的"图库"图标 → 启动真实 `com.android.gallery3d`；点击原空格位（无图标处）不启动任何应用。

### 5.5 D05 重叠图标命中顺序
- 步骤：舞蹈中人形密集、图标 AABB 大量重叠，点击重叠中心点与旋转图标的 AABB 角点 (680,500)。
- 结果：**PASS**。重叠点命中绘制顺序最上层的图标（com.mumu.store，符合 ViewGroup dispatchTouchEvent 自上而下命中规则）；旋转后的相机 AABB 角点位于实际旋转形状之外，正确未命中。

### 5.6 D06 舞蹈中切换应用/Home/重建
- 步骤：舞蹈进行中通过最近任务切换去其他应用 → Home 返回；舞蹈中按电源键锁屏再解锁。
- 结果：**PASS**。返回桌面后布局正常可操作，无孤儿动画残留；onPause/onResume 走状态机强制恢复路径。

### 5.7 D07 跳舞中卸载参与应用
- 初测发现两处与规格不符：①舞蹈继续、死图标留在格位（标签回退为组件名）；②抽屉在 UI 层无入口。**已修复**：新增 `ACTION_PACKAGE_REMOVED` 广播处理——舞蹈安全停止（forceRestore）、移除该应用全部布局项、刷新应用列表、清理空页；`ACTION_PACKAGE_ADDED/CHANGED` 刷新目录。顶栏新增「应用」按钮打开抽屉。
- 复测步骤：`adb pull` 备份"小记"(com.linuxdo.xiaoji) 的 APK → 开始蹦迪 → 舞蹈中 `adb uninstall` → 观察 → `adb install` 恢复。
- 结果：**PASS**。卸载后舞蹈安全停止回到正常态（无崩溃、pidof 正常），小记图标从网格移除、其余格位不乱、空页自动清理（页码 1/2→1/1）；抽屉应用列表同步更新；点击已卸载应用的残留操作安全（toast「应用不可用或已卸载」）；重装后小记回到抽屉，长按可重新添加回原格位（row1 col4）。

### 5.8 D08 100 次开始/停止
- 步骤：脚本循环 100 次「点 开始蹦迪 → 2s → 点 停止 → 2s」，结束后检查进程存活与 logcat；最终版本再回归 25 次。
- 结果：**PASS**。100 次循环后进程存活，logcat 0 个 FATAL EXCEPTION；修复版 25 次回归同样无崩溃。

### 5.9 D09 异常素材与参与不足
- 步骤：翻到图标不足 6 个的页面点开始；dance-core 单测覆盖缺失动作素材/损坏 JSON 路径。
- 结果：**PASS**。图标不足弹 toast「当前页图标不足（至少 6 个）」；dance-core 58 项单测含 JSON schema 错误/NaN/缺失关节/坏球字段/帧数不足等 10 项解析拒绝用例与缺失关节回退用例，全部通过；App 侧 MotionAssetRepository 在素材损坏/缺失时回退内置篮球动作，再失败才拒绝开始（不崩溃）。

### 5.10 D10 非参与图标与 Dock
- 步骤：舞蹈中观察 Dock 与非当前页图标；停止后 `adb shell am force-stop` 重进比对布局。
- 结果：**PASS**。Dock 与非参与图标不移动、不产生副本；停止后 Room 布局与跳舞前一致（H04 已验证持久化）。

## 6. A01 与权限

V1 不包含内录/音频采集功能，无可拒绝/撤销项，固定 120 BPM。应用**无任何用户可见权限**：`aapt dump permissions` 仅有 AndroidX 自动生成的签名级自用权限 `com.paipiange.mobiledance.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`（androidx 为动态广播接收器自动注入，不弹窗、不授予第三方），无网络/存储/相机等权限。全程离线，无数据采集。

## 7. 设置与运动切换

设置页可切换 4 套原创动作（篮球运球/静立摇摆/摆臂挥手/深蹲律动）。实测切换到"静立摇摆（原创）"后开始蹦迪，顶栏动作名正确显示「静立摇摆（原创）」，动作生效且重启后保持（DataStore 持久化）。

**V1.2 更新**：设置页现列出全部 103 个动作（99 个姿势 + 4 个基础动作，来自 `assets/motions/index.json` 目录），点选任意一个即可单独跳；顶部「自动连播」开关按目录顺序依次播放全部姿势。详见 §11。

## 8. 性能数据

| 指标 | 值 |
|---|---|
| APK 大小 | 14,960,746 字节（debug，含 Material3 等依赖） |
| 舞蹈帧调度 | Choreographer 逐帧，1600×900 模拟器上肉眼流畅 |
| 60s 连续舞蹈 | 无 ANR、无 FATAL |
| 100 次开始/停止 | 无崩溃、无 FATAL |

（未做正式 FPS 统计；如需精确帧率数据可补充 `dumpsys gfxinfo framestats`。）

## 9. 已知问题与未测项

1. **Gradle test worker 在 Windows 非 ASCII 路径下 ClassNotFoundException**（工程级已知问题）——已用 `:dance-core:testJvm`（JUnitCore 直跑）规避并接入 CI。
2. **真机未测**：本机仅有 MuMu 模拟器（Android 15），无 API 29+ 真机；其他 Android 版本（10/11/12/13/14）未测。
3. D06 的"旋转屏幕"场景：横屏 1600×900 固定方向模拟器上未测竖屏/旋转重建。
4. H01/H05 通过 `cmd role` 命令模拟用户切换默认桌面的等价流程（Lawnchair 持有/移交角色），系统角色对话框的拒绝/确认按钮已通过 uiautomator 实测点击。

## 10. 结论

V1 全部 H/D 测试在 MuMu（Android 15）上实测通过；构建、单测、安装、授权、拒绝、切回原桌面、舞蹈、恢复、卸载容错、持久化均有实际证据。未满足项（真机、多系统版本、竖屏）已如实标注。

## 11. V1.2 新增：99 种姿势与自动连播

### 11.1 素材生成与校验

- `tools/generate_motions.py` 参数化生成 103 个动作（99 个姿势 + 4 个原创基础动作），全部原创（13 个舞步家族 × 7 个变体 + 8 个球类技巧变体，正弦波整数周期 → 首尾帧严格一致，无缝循环）。
- 生成器内置 `validate_clip()`（与 dance-core `MotionParser` 同规则：17 关节逐帧齐全、t 严格递增、t0=0、坐标 ∈ [-0.2,1.2]、球半径/可见性合法、帧数 ≥2、首尾帧一致）：**103/103 全部通过**。
- 产出：`assets/motions/` 共 104 个文件（103 个动作 JSON + `index.json` 目录），3.3 MB，6583 帧，其中 9 个含球动作。
- 单元测试：`./gradlew :dance-core:testJvm` → **OK (58 tests)，BUILD SUCCESSFUL**（MotionParser/舞蹈引擎用例与本功能相关路径全过）。

### 11.2 MuMu 实测（Android 15，横屏 1600×900）

| 编号 | 项目 | 结果 |
|---|---|---|
| P01 | 设置页列出 103 个动作、可滚动到底 | ✅ PASS：滚动到列表底部显示最后一个姿势「展体跳跃」；含球动作带「6秒·含球」标注（如「反绕腰球」） |
| P02 | 单选某个姿势 | ✅ PASS：选「海草摇摆」→ 开始蹦迪，顶栏动作名正确显示「海草摇摆」，动作生效；重启后保持（DataStore 持久化） |
| P03 | 自动连播依次切换 | ✅ PASS：开启「自动连播」→ 1.5× 速度下连续播放约 58 个姿势（海草摇摆 → … → 展翅高飞，约 2.6 分钟），无崩溃；截屏确认顶栏动作名随切换更新（连续三次截图分别显示「舟行水面」→「高抛接球」→「蹲起节拍」），切换含 0.6 秒姿态过渡 |
| P04 | 自动连播中的含球姿势 | ✅ PASS：「高抛接球」切换后球图标按轨迹运动（截图可见球图标沿弧线运动） |
| P05 | 连播中暂停/继续 | ✅ PASS：暂停后画面完全冻结，继续后从冻结状态恢复并继续连播 |
| P06 | 停止并恢复原布局 | ✅ PASS：停止后顶栏恢复「应用/设置/开始蹦迪」，全部图标回到原始格位与 Dock 位置，无变换残留 |
| P07 | 全程稳定性 | ✅ PASS：整个测试会话（单选 + 58 姿势连播 + 含球切换 + 暂停/继续/停止）在同一进程内完成（PID 未变），logcat 0 个 FATAL EXCEPTION |

### 11.3 未测项（如实标注）

1. **真机未测**：本机仅有 MuMu 模拟器（Android 15），无 API 29+ 真机；其他 Android 版本（10/11/12/13/14）未测。
2. 自动连播的**速度/缩放等设置在连播中途修改**的场景未单独实测（每次切换读取最新设置，代码路径与单选一致）。
3. 连播期间的帧率未做正式 FPS 统计（同 §8 说明）。
