# 动作素材来源说明（ASSET PROVENANCE）

MobileDance 采用**路线 A：独立自制**（详见 `docs/SPEC.md` 第 17 节），不包含、不改编任何第三方动作素材。

## 素材清单

| 文件 | 内容 | 来源 |
| --- | --- | --- |
| `app/src/main/assets/motions/idle.json` | 静立呼吸摇摆（4s，120BPM） | 自研生成 |
| `app/src/main/assets/motions/wave.json` | 摆臂挥手（4s，120BPM） | 自研生成 |
| `app/src/main/assets/motions/squat.json` | 深蹲律动（4s，120BPM） | 自研生成 |
| `app/src/main/assets/motions/basketball.json` | 原地运球（8s，120BPM，含球轨迹） | 自研生成 |
| `tools/generate_motions.py` | 上述 JSON 的生成器脚本 | 自研（作者 paipiange） |
| 应用图标（`ic_launcher_*`） | 渐变背景 + 简化人形矢量 | 自研绘制（XML 矢量） |

## 生成方式

全部动作由仓库内脚本 `tools/generate_motions.py` **程序化生成**：

- 17 关节点骨架（nose/neck/root/双肩/双肘/双腕/双髋/双膝/双踝/双耳），`top_left_normalized` 归一化坐标；
- 以 120 BPM 为参考节拍、15 fps 关键帧、首尾姿态一致保证循环无缝；
- 动作规律为原创设计的正弦叠加运动（呼吸摇摆、挥手、深蹲、运球），非对任何现成舞蹈编排、动作捕捉或第三方素材的复制或改编。

重新生成：`python3 tools/generate_motions.py`（输出到 `app/src/main/assets/motions/`）。

## 许可

- 动作素材：CC BY 4.0（署名许可，全文见 `LICENSE-ASSETS.md`；署名要求见 `NOTICE.md`，原作者 paipiange）。
- 生成脚本与代码：MIT（见 `LICENSE`）。
- 未使用 desktopdance 等任何第三方动作素材（路线 B 明确未采用）。

## 依赖的第三方库（仅代码依赖，无素材）

| 库 | 用途 | 许可 |
| --- | --- | --- |
| Kotlin / kotlinx.coroutines / kotlinx.serialization | 语言与基础库 | Apache-2.0 |
| AndroidX（appcompat、recyclerview、constraintlayout） | UI 组件 | Apache-2.0 |
| Room / DataStore | 本地存储 | Apache-2.0 |
| Material3 | UI 风格 | Apache-2.0 |
| JUnit | 单元测试 | EPL-1.0 |
