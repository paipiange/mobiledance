# 拍片哥手机桌面蹦迪（MobileDance）

> 应用名：**拍片哥手机桌面蹦迪**（MobileDance）。仓库地址：https://github.com/paipiange/mobiledance
>
> English: see [English section](#english) below.

把手机桌面变成舞台：**真实的 App 图标**聚集成一个人形，跟着节拍打球、跳舞、摆姿势，跳完再回到原位。跳舞期间图标依然是真实的应用入口，随时可点、可拖。

- 纯 Kotlin 原生实现（无 WebView / Flutter / 动态壁纸 / 悬浮窗）
- 舞蹈全程离线运行；仅「检查更新」联网访问 GitHub Releases
- 真实桌面：工作区、Dock、抽屉（支持**拼音搜索**）、拖拽排序、长按菜单（移除/应用信息/卸载）、布局持久化
- 独立自研舞蹈引擎 `dance-core`（JVM 纯模块，58 个单元测试）
- 原创动作素材（程序化生成，CC BY 4.0 署名许可，无第三方动作素材）
- **124 个内置动作**：120 个姿势（16 个舞步家族 + 球类技巧）+ 4 个基础动作；设置页下拉任选一个，也可**自动连播**依次跳完
- **跳舞中姿势预览**：左下角火柴人实时预览当前动作（含球轨迹），顶栏「下一个」随时换下一曲
- **在线更新**：设置页显示当前版本与 GitHub 地址；「检查更新」对比 GitHub Releases 最新版，一键下载并拉起系统安装器；**下载慢/失败时自动切换镜像加速**；启动时静默检查，有新版本设置按钮亮红点
- **中英双语**：界面与动作名随系统语言（Android 13+ 可在「应用语言」里单独设置）；**设置页内也可直接选语言**（跟随系统 / 简体中文 / English，即时生效）
- **官方网站**：https://paipiange.com/mobiledance/index.html （源码 `website/index.html`，含 APK 下载、镜像与夸克网盘入口）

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

### 安装（真机 / 模拟器通用）

1. 下载 APK：GitHub Releases 页 https://github.com/paipiange/mobiledance/releases 选择最新版本下载 APK；国内网络也可用夸克网盘 https://pan.quark.cn/s/4096b288570a （手动维护，版本更新时同步上传；或用下面命令安装本机构建产物）。
2. 手机上允许「安装未知来源应用」（首次安装时系统会引导，或在 系统设置 → 应用 → 特殊应用权限 → 安装未知应用 中授权）。此权限仅用于安装本应用的后续更新。
3. 打开应用，点「设置为默认桌面」；系统弹出「默认桌面」选择时选 **MobileDance**（或按引导去系统桌面设置中切换）。
4. 桌面顶栏点「开始蹦迪」；顶栏「应用」开抽屉；「设置」调动作/速度等。

开发调试时可直接授 HOME 角色（仅 debug）：

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
adb shell cmd role add-role-holder android.app.role.HOME com.paipiange.mobiledance
```

### 换回原桌面 / 卸载

- 换回原桌面：系统设置 → 应用 → 默认应用 → 桌面（Home）→ 选回原厂桌面。
- 卸载：系统设置 → 应用 → 拍片哥手机桌面蹦迪 → 卸载（卸载前系统会先让你确认桌面已切换）。

## 功能一览

| 功能 | 说明 |
| --- | --- |
| 真实 HOME 桌面 | 通过 RoleManager 申请 ROLE_HOME；真实图标、真实点击启动、无伪造 |
| 图标跳舞 | 采集当前页图标 → 聚集成 17 关节人形 → 按动作数据逐帧插值表演 → 平滑复位 |
| 124 个动作 | 120 个姿势（摇摆/挥手/弹跳/深蹲/出拳/举手/扭腰/画圈/点步/点头/振翅/划船/开合跳/擦玻璃/骑马/手势舞/球类）+ 4 个基础动作，设置页下拉列表选择 |
| 自动连播 | 设置开启后依次跳完全部动作，换曲时平滑过渡（0.6s morph），顶栏实时显示当前动作名 |
| 姿势预览 | 跳舞时左下角卡片实时画当前动作火柴人（17 关节 + 球轨迹），与动作名同步切换 |
| 下一个 | 舞蹈顶栏一键切到目录顺序的下一曲（单曲/连播均可用），选择持久化 |
| 球轨迹 | 运球/抛球/绕腰球等动作含球轨迹，用最后一个图标当球，带旋转与节奏 |
| 跳舞中交互 | 图标始终可点（命中测试随变换生效）；点开 App 自动复位 |
| 暂停 / 变速 | 表演中可暂停/继续，0.5×–2.0× 变速（连播时变速同样加快换曲） |
| 布局持久化 | Room 数据库保存页面/图标/Dock 布局，重启恢复 |
| 抽屉拼音搜索 | 输入全拼或首字母即可命中中文应用（如 `taobao`/`tb` → 「淘宝」），英文名直接匹配 |
| 长按图标菜单 | 长按图标原地松开弹出菜单：移除（不卸载）/应用信息/卸载（系统应用隐藏卸载）；长按后拖动仍是排序 |
| 图标自动刷新 | 应用安装/卸载/更新实时同步：新增进抽屉、卸载清桌面残留、更新换图标（lastUpdateTime 双层缓存失效）；抽屉「刷新」一键全量重载 |
| 在线更新 | 设置页「关于与更新」：显示当前版本与 GitHub 地址；「检查更新」查 GitHub Releases 最新版（版本三段比较），下载 APK 并拉起系统安装器；直连慢/失败自动换镜像加速；启动静默检查新版本（设置按钮红点 + 提示） |
| 中英双语 | 全部界面文案 + 动作名双语，随系统语言切换（Android 13+ 支持 per-app 语言）；设置页「语言」可单独选择（跟随系统 / 简体中文 / English），即时生效 |
| 设置页返回 | 设置页标题行新增「返回」按钮，一键退出设置回到桌面 |
| 官方网站入口 | 设置页「关于与更新」新增官方网站链接（paipiange.com/mobiledance/index.html） |
| 安全退出 | 顶栏红色「退出」直接关闭应用（落到原桌面）；「设置 → 系统桌面设置」可换回原厂桌面 |

## 更新与签名

- 应用内更新：设置 → 关于与更新 → 检查更新。下载直连 GitHub，失败或过慢（滚动 4 秒窗口速率低于 16KB/s）时自动依次尝试 `gh-proxy.com`、`ghproxy.net`、`ghfast.top` 镜像加速；取消下载随时可用（半截文件自动删除）。
- GitHub Actions 在打 `v*` tag 时自动构建 APK 并附到同名 Release。
- **签名说明**：为保证任意渠道下载的 APK 都能互相覆盖升级，本仓库在 `keystore/` 内共享一份调试签名（密码为公开的 Android 调试密钥约定值），本地与 CI 构建签名完全一致。这意味着任何拿到仓库的人都能伪造本应用的"更新包"——请只从本仓库的 Releases 页下载安装。这是个人项目在「更新连续性」与「签名私密性」之间的公开取舍。

## 测试状态（如实）

- **已充分实测**：MuMu 模拟器（Android 15，900×1600 竖屏），覆盖桌面、蹦迪、抽屉、拖拽、更新全链路、双语、稳定性（0 FATAL、58/58 单测）。详见 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。
- **真机未测**：目前没有真机验证记录。不同厂商系统（尤其 HOME 角色与窗口形态差异）可能出现本仓库未覆盖的问题。
- **反馈问题**：请在 GitHub Issues 提交，附上设备型号、Android 版本、现象截图/描述，便于排查。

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
    home/              桌面：工作区/页面/Dock/顶栏/图标/拖拽/长按菜单
    drawer/            应用抽屉（拼音搜索）
    launcher/          ROLE_HOME 控制、应用列表、点击启动、图标缓存
    storage/           Room 布局库 + DataStore 设置
    dance/             动画控制器：状态机 IDLE→GATHERING→DANCING↔PAUSED→RETURNING
    settings/          设置页（含在线更新）
    update/            更新管理（GitHub Releases + 镜像回退）
    util/              拼音索引（ICU Han-Latin）
  src/main/assets/motions/  原创动作素材（4 基础 + 120 姿势 + index.json 目录）
  src/main/res/        中英双语资源（values / values-en）
docs/                  SPEC 规格、架构说明、测试报告、素材来源
tools/generate_motions.py   动作素材生成器（自研，MIT，含 124 个动作与内置校验）
keystore/              共享调试签名（本地与 CI 一致）
website/index.html     官方网站（自包含单文件：APK 下载 + 镜像 + 夸克网盘 + 安装说明，中英切换）
.github/workflows/     CI：单测 + 构建 + tag 自动发布 APK
```

详见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) 与 [docs/TEST_REPORT.md](docs/TEST_REPORT.md)。

## 许可

- 代码与生成脚本：MIT（详见 `LICENSE`）；动作素材：CC BY 4.0（详见 `LICENSE-ASSETS.md`）
- 署名：原作者 **paipiange（拍片哥）**；任何使用、修改、再分发或衍生作品须保留原作者署名（详见 `NOTICE.md`）
- 隐私：舞蹈全程离线、零数据收集；仅更新检查联网（详见 `PRIVACY.md`）

---

<a name="english"></a>
## English

**MobileDance** turns your phone's home screen into a stage: real app icons gather into a human figure, dance to the beat (basketball, poses, ball tricks), then return to their places. Icons stay real app shortcuts the whole time.

- Native Kotlin (no WebView/Flutter), offline dancing, real HOME launcher (ROLE_HOME), Room-backed layout, drawer with pinyin search, long-press icon menu, 124 built-in original motions (CC BY 4.0), auto-play, posture preview, bilingual UI (zh/en, per-app language on Android 13+, or switch inside Settings), back button on the Settings page.
- Official website: https://paipiange.com/mobiledance/index.html (source: `website/index.html`, with APK download + mirror + Quark netdisk links).
- Online update via GitHub Releases with automatic mirror fallback (`gh-proxy.com` → `ghproxy.net` → `ghfast.top`) when the direct download is slow or fails; silent update check at startup with a red badge on the Settings button.
- Build: `./gradlew :app:assembleDebug` (JDK 17). Install: download the APK from [Releases](https://github.com/paipiange/mobiledance/releases) or the Quark netdisk (https://pan.quark.cn/s/4096b288570a, manually maintained), allow "install unknown apps" (used only for installing this app's updates), open the app and set it as default home.
- **Honest test status**: fully verified on a MuMu emulator (Android 15, portrait). **Not yet tested on a real device** — please report issues with device model and Android version.
- License: MIT (code & generator), CC BY 4.0 (motion assets). Original author: paipiange (拍片哥) — derivatives must retain attribution (see `NOTICE.md`). Privacy: no data collection; only update checks go online (`PRIVACY.md`).
