# 拍片哥手机桌面蹦迪（MobileDance）

> 应用名：**拍片哥手机桌面蹦迪**（MobileDance）。仓库地址：https://github.com/paipiange/mobiledance

把手机桌面变成舞台：**真实的 App 图标**聚集成一个人形，跟着节拍打球、跳舞、摆姿势，跳完再回到原位。跳舞期间图标依然是真实的应用入口，随时可点、可拖。

- 纯 Kotlin 原生实现（无 WebView / Flutter / 动态壁纸 / 悬浮窗）
- 离线运行，仅「检查更新」联网访问 GitHub Releases；更新后自动失效旧图标缓存
- 真实桌面：工作区、Dock、抽屉、拖拽排序、布局持久化
- 独立自研舞蹈引擎 `dance-core`（JVM 纯模块，58 个单元测试）
- 原创动作素材（程序化生成，MIT 许可，无第三方动作素材）
- **103 个内置动作**：99 个姿势（13 个舞步家族 + 球类技巧）+ 4 个基础动作；设置页下拉任选一个，也可**自动连播**依次跳完
- **跳舞中姿势预览**：左下角火柴人实时预览当前动作（含球轨迹），顶栏「下一个」随时换下一曲
- **在线更新**：设置页显示当前版本与 GitHub 地址，「检查更新」对比 GitHub Releases 最新版，一键下载并拉起系统安装器

## 快速开始

### 构建

需要 JDK 17。仓库自带 Gradle Wrapper：

```bash
./gradlew :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

单元测试（dance-core，58 个用例）：

```bash
./gradlew :dance-core:test
```

> 注：Windows 下若项目路径含非 ASCII 字符，Gradle 官方 test worker 无法加载测试类（ClassNotFoundException），本仓库已内置 JUnitCore 直跑方案（`testJvm`）自动替代，测试结果一致。

### 安装与使用

1. `adb install app/build/outputs/apk/debug/app-debug.apk`
2. 打开应用，按引导把 MobileDance 设为默认桌面（系统 HOME 角色）
3. 桌面顶栏点「开始跳舞」，图标聚集成人形开始表演；随时点「停止」复位
4. 顶栏「应用」打开抽屉（搜索、启动、长按添加到桌面）；「设置」可调整：动作（下拉任选 103 个姿势 / 自动连播）、速度、舞台大小、图标数量、BPM 等
5. 跳舞时左下角卡片实时预览当前姿势（火柴人 + 动作名）；顶栏「下一个」直接换下一曲；「暂停/继续/停止」随时控制
6. 应用新增/删除/更新后图标自动刷新（删除的桌面图标自动清理，抽屉点「刷新」可手动全量重载）

开发调试时可直接授 HOME 角色（仅 debug）：

```bash
adb shell cmd role add-role-holder android.app.role.HOME com.paipiange.mobiledance
```

## 功能一览

| 功能 | 说明 |
| --- | --- |
| 真实 HOME 桌面 | 通过 RoleManager 申请 ROLE_HOME；真实图标、真实点击启动、无伪造 |
| 图标跳舞 | 采集当前页图标 → 聚集成 17 关节人形 → 按动作数据逐帧插值表演 → 平滑复位 |
| 103 个动作 | 99 个姿势（摇摆/弹跳/深蹲/出拳/举手/扭腰/画圈/点步/点头/振翅/划船/开合跳/球类）+ 4 个基础动作，设置页下拉列表选择 |
| 自动连播 | 设置开启后依次跳完全部姿势，换曲时平滑过渡（0.6s morph），顶栏实时显示当前动作名 |
| 姿势预览 | 跳舞时左下角卡片实时画当前动作火柴人（17 关节 + 球轨迹），与动作名同步切换 |
| 下一个 | 舞蹈顶栏一键切到目录顺序的下一曲（单曲/连播均可用），选择持久化 |
| 球轨迹 | 运球/抛球/绕腰球等动作含球轨迹，用最后一个图标当球，带旋转与节奏 |
| 跳舞中交互 | 图标始终可点（命中测试随变换生效）；点开 App 自动复位 |
| 暂停 / 变速 | 表演中可暂停/继续，0.5×–2.0× 变速（连播时变速同样加快换曲） |
| 布局持久化 | Room 数据库保存页面/图标/Dock 布局，重启恢复 |
| 设置 | 动作下拉选择、自动连播、速度、舞台大小、图标数量、BPM、显示标签、性能锁、低功耗降帧 || 安全退出 | 顶栏红色「退出」直接关闭应用（落到原桌面）；「设置 → 系统桌面设置」可换回原厂桌面 |
| 图标自动刷新 | 应用安装/卸载/更新实时同步：新增进抽屉、卸载清桌面残留、更新换图标（lastUpdateTime 双层缓存失效）；抽屉「刷新」一键全量重载 |
| 在线更新 | 设置页「关于与更新」：显示当前版本与 GitHub 地址；「检查更新」查 GitHub Releases 最新版（版本三段比较），下载 APK 并拉起系统安装器 |

## 项目结构

```
dance-core/            独立 JVM 舞蹈引擎（动作解析/采样/关节分配/舞台映射/姿态计算）
  src/main/kotlin/com/paipiange/dancecore/
    motion/            动作 JSON 解析与校验（schema v1）
    engine/            采样器、图标分配、舞台映射、DanceEngine
    tempo/             120BPM 参考节拍换算
    math/              插值与角度工具
app/
  src/main/java/com/paipiange/mobiledance/
    onboarding/        首次引导（设为默认桌面）
    home/              桌面：工作区/页面/Dock/顶栏/图标/拖拽
    drawer/            应用抽屉
    launcher/          ROLE_HOME 控制、应用列表、点击启动、图标缓存
    storage/           Room 布局库 + DataStore 设置
    dance/             动画控制器：状态机 IDLE→GATHERING→DANCING↔PAUSED→RETURNING
    settings/          设置页
  src/main/assets/motions/  原创动作素材（4 基础 + 99 姿势 + index.json 目录）
docs/                  SPEC 规格、架构说明、测试报告、素材来源
tools/generate_motions.py   动作素材生成器（自研，MIT，含 103 个动作与内置校验）
```

详见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) 与 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。

## 许可

- 代码与素材：MIT（详见 `LICENSE`、`docs/ASSET_PROVENANCE.md`）
- 隐私：完全离线、零权限、零数据收集（详见 `PRIVACY.md`）
