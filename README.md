# 星夜画师 · Starry Painter

> **分支说明**：`collab/orderguard-0.4.6-20261210` 接续 `main` 的 `ea4fa2a`，包含衡序定向兼容修复和 2026-12-11 星夜画师全面重做。
> 当前职业、14 条天赋、道具与收藏品数值见 [内容清单](docs/CONTENT.md)，关键系数集中在 [VgBalance.java](src/main/java/com/immortaladdon/vangogh/VgBalance.java)。

Minecraft 1.20.1 / Forge 47.4.23 / Java 17，为《永生》公测 1.3-hotfix1 制作的梵高主题 DLC 职业。

攻击积攒「颜料」，达到 60 点切换为向日葵光色调，低于 45 点回落星夜暗色调；命中叠加「色斑」并在满层时引爆。主动技能消耗颜料，展开星夜或向日葵领域，为队伍提供对应增益；自身向日葵领域期间锁定光色调。

![职业与天赋图标](docs/images/talents.png)

![颜料 HUD](docs/images/preview_hud.png)

## 职业内容

- 1 个职业「星夜画师」，通过 `immortal_dlc` 框架注册。
- 颜料上限 100，向日葵天赋增加 40；战斗中不衰减，脱战后每秒衰减 2。
- 被动「厚涂」：基础 / 升级均在 8 层引爆，伤害倍率为 550% / 750% 攻击力；暗色调溅射并连锁叠层，光色调增伤、无视防御并治疗，过量治疗转护盾。
- 主动「星夜降临 / 向日葵升起」：双形态按等级成长，支持颜料灌注、引爆延长领域与自然结束时的「终笔破画」。
- 14 条天赋（1 条团队、3 条专属、10 条通用）、5 个自定义效果、5 件物品和 11 件收藏品。
- 团队天赋「群星共绘」消耗 1 点天赋能量启用，提供队友标记增伤、暴击叠层与领域团队增益。
- 左下角紧凑颜料 HUD。

## 油画领域与打击反馈

2026-12-07 的协作成果已整理为一套完整实现：

- 蓝色领域：连续油画天幕、双涡星月、柏树与村落、全周景物和流动笔触。
- 黄色领域：向日葵花冠、麦浪、群鸦和暖色云流。
- 色斑附着、两种引爆、自画像与咖啡座等事件的油彩反馈。
- 真实碰撞顶面投影、台阶裁切、跳跃锚定、纹理过滤，以及地形之后、实体之前的领域覆盖。
- 每次成功施法独立有 10% 概率出现奶娃油画彩蛋：按施法时世界昼夜选图，夜晚为站姿、白天为大笑，与蓝黄领域形态独立。
- 标准 / 低配画质、客户端预览命令、独立演示包与验证工具。

实现入口、当前功能和历史记录见 [特效说明](docs/starry-night-vfx/README.md)，完整合并范围与验证边界见 [协作合并说明](docs/collaboration-20261207.md)。

## 环境与联机

| 依赖 | 要求 |
| --- | --- |
| Minecraft | 1.20.1 |
| Forge | 47.4.23 |
| Java | 17 |
| 永生核心 | 公测 1.3-hotfix1，`immortal` |
| DLC 框架 | `immortal_dlc` ≥ 2.7.0；已验证真实 2.7.2 |

联机请同步更新服务端和客户端。新增服务端色调同步字段后 `vangogh:main` 升至协议 **3**；`vangogh:starry_vfx` 与 `vangogh:paint_vfx` 为 1，`vangogh:domain_paint` 为 2。协议不兼容时 Forge 会拒绝新旧客户端与服务端混连。

原生验证保留 Oculus loader、关闭 shader pack；远程多人及启用第三方光影的组合仍待实测。

安装衡序（序衡）0.4.6 且当前主机有可用 DCR 后端时，可在「DLC 内容开关」管理星夜画师的职业、天赋和事件。星夜画师没有独立武器池。衡序为可选依赖，开关行为与复测步骤见[衡序定向兼容](docs/orderguard-0.4.6.md)。

## 构建与安装

本工程使用 `javac` 和 Python 标准库打包，无需 Gradle。Windows 本机构建使用 `D:/java17`：

```powershell
python tools/build_local.py --mode full --framework 'D:/path/to/immortal-dlc-framework.jar'
python tools/build_local.py --mode lab
```

其他电脑需显式指定 Java、libraries、Forge 版本 JSON 和核心路径，详见 [构建说明](docs/starry-night-vfx/build.md)。

- 正常游玩使用 `dist/vangogh-0.1.0.jar`，需要上述核心与框架。
- 纯视觉预览使用 `dist/vangogh-starry-vfx-lab-0.1.0.jar`，仅依赖 Forge / Minecraft。
- 两个包使用同一个 modid，一次只安装其中一个。将所选 JAR 放入游戏 `mods` 目录。

2026-12-11 推送前，使用 Java 17、永生公测 1.3-hotfix1 和真实 DLC 框架 2.7.2 完成全部 45 个 Java 源文件的编译核对（`--mode full --compile-only`）。此次核对未启动游戏，新增玩法的实机表现需试玩确认。构建产物和日志不纳入 Git。

历史资源清理记录：2026-12-07 的 full 包为 11,942,834 字节，SHA-256 `c7b4ebed89df2462b42ac3cd14e018d51913c5b2d5eb75db93a3825b0d1c2866`。此前完成原生验收的包为 `23209d96…c892569`；清理版保留全部 74 个 class 的原字节，资源差异和当时的验收继承边界见 [资源审计](docs/starry-night-vfx/resource-audit-20261207.json)。

## 本地预览

进入世界后执行，完整包和演示包均支持：

```text
/starryvfx play
/starryvfx easter night
/starryvfx easter day
/starryvfx stop
/starryvfx quality standard
/starryvfx quality low
/starryvfx status
```

彩蛋命令会强制显示对应油画，无需转职，也不消耗颜料、不造成伤害。抬头看天顶，约 2.7 秒开始显现、4.5 秒完全展开；`stop` 淡出结束。真实技能仍按每次成功施法 10% 抽取。

## 开发入口

| 路径 | 用途 |
| --- | --- |
| `src/main/java/com/immortaladdon/vangogh/` | 职业、领域、被动、天赋、物品、HUD 与网络 |
| `src/main/java/com/immortaladdon/vangogh/vfx/` | 领域、笔触、打击和地面投影几何 |
| `src/main/java/com/immortaladdon/vangogh/client/vfx/` | 客户端渲染、画布、材质、氛围与预览指令 |
| `src/main/resources/assets/vangogh/` | 像素图标、油画纹理、GLSL 和音效 |
| `tools/build_local.py` | full / lab 构建及依赖、资源、Java17 校验 |
| [tools/starry-night/](tools/starry-night/README.md) | 专项检查、场景导出、工作台与历史工具 |
| `tools/native-src/` | 独立原生测试 mod 源码，不打入发行包 |

原有 `build.sh` 和 `selftest.ps1` 保留为作者环境入口，使用前需适配路径。自检会修改测试世界；日志出现 `DONE` 本身不能代替专项断言与正常保存退出的检查。

## 美术与许可

原有职业图标使用大都会博物馆开放数据中的梵高原作裁切；新增油画素材、程序笔触和合成音效的来源见 [素材说明](docs/starry-night-vfx/assets.md)。仓库不包含永生核心或外部 DLC 框架。

[Apache-2.0](LICENSE)。原有模组元数据的许可字段保留上游状态，与仓库许可证的差异记录在协作说明中。
