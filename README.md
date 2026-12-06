# 星夜画师 · Starry Painter

<sub>Minecraft 1.20.1 / Forge 47.4.23 · 为《永生》肉鸽地图制作的梵高主题 DLC 职业</sub>

**用「颜料」把资源变成形态**：攻击攒颜料，满 60 从「星夜（暗）」翻转为「向日葵（光）」，
用「色斑」叠层后一刀引爆。团队领域 + 双元素 + 资源节奏，是这套职业的核心。

![职业与天赋图标](docs/images/talents.png)

| 左下角颜料 HUD |
|---|
| ![颜料 HUD](docs/images/preview_hud.png) |

---

## 特性

- **1 个职业**：星夜画师（`STARRY_PAINTER`），通过 `immortal_dlc` 框架的 `DlcApi` 注册
- **资源机制**：颜料（0~100，向日葵 +30），命中/暴击/击杀/节点/引爆获取，每秒自然 -1
- **被动「厚涂」**：近战叠色斑（上限 8，升级后 12），满层引爆 480%/620% 攻击力，双元素形态差异
- **主动「星夜降临 / 向日葵升起」**：双形态领域，颜料灌注（每 20 点 +1 半径 / +1s）
- **3 条专属天赋 + 7 条通用天赋**（通用天赋任何职业可用，零职业资源依赖）
- **5 个自定义效果**：色斑 / 星河 / 自画像 / 时滞 / 暖意
- **5 件物品 + 11 件收藏品**（id 200000–200010）
- **自绘 HUD**：左下角紧凑颜料胶囊，无外发光，避开原版血条

## 环境要求

| 项 | 版本 |
|---|---|
| Minecraft | 1.20.1 |
| Forge | 47.4.23 |
| 本体 | 永生 公测 1.3-hotfix1（`immortal`） |
| 框架 | [immortal_dlc](https://github.com/) ≥ 2.7.0 |

## 构建

不依赖 Gradle，直接用 `javac + jar`：

```bash
# 1. 修改 build.sh 顶部的 JDK / libraries / 本体 jar / 框架 jar 路径
# 2. 构建
bash build.sh
# 产物：dist/vangogh-0.1.0.jar
```

```bash
cp dist/vangogh-0.1.0.jar <游戏目录>/mods/
```

## 实机自检

`selftest.ps1` 会复制测试存档、启动客户端、自动选职业/发天赋/施法/引爆假人，
日志出现 `[Selftest] DONE` 后退出：

```bash
powershell -NoProfile -ExecutionPolicy Bypass -File selftest.ps1 -TimeoutSeconds 280
```

## 玩法

1. 开局选择「星夜画师」。
2. 近战命中叠「色斑」，满层后下一次命中引爆；暗形态溅射、光形态增伤回血。
3. 颜料 ≥ 60 施放技能进入「向日葵」形态，施放会清空颜料回到「星夜」。
4. 领域内队友获得对应增益，敌人持续叠层并被减速。

## 目录结构

```
src/main/java/com/immortaladdon/vangogh/
├─ VangoghDLC.java      @Mod 入口
├─ VgProf.java          职业 + 颜料资源
├─ VgSkill.java         DlcSkill 适配
├─ VgDomain.java        双形态领域 tick
├─ VgPassive.java       色斑与引爆
├─ VgTalents.java       天赋注册
├─ VgBuffs.java         自定义效果
├─ VgStats.java         属性刷新
├─ VgEvents.java        事件挂载
├─ VgNodes.java         节点分发
├─ VgNetwork.java       颜料同步
├─ VgItems.java         物品
├─ VgTreasures.java     收藏品
├─ VgSelfTest.java      自检
├─ mixin/VgRouteMapMixin.java
└─ client/VgHud.java    HUD
src/main/resources/     mods.toml / mixins.json / 图标 / 模型 / 语言
tools/                  图标与模型生成脚本（Python + Pillow）
docs/                   设计稿、内容清单、实现说明
```

## 改数值

| 位置 | 内容 |
|---|---|
| `VgPassive.java` | 层数上限、引爆倍率、溅射比例 |
| `VgSkill.java` / `VgDomain.java` | 冷却、耗蓝、领域时长与半径 |
| `VgProf.java` | 颜料上限、黄调阈值 |
| `VgStats.java` | 领域光环与各天赋属性 |
| `client/VgHud.java` | HUD 尺寸、位置、配色 |

## 美术与版权

- 图标取自**大都会博物馆开放数据**（Met Open Access，公有领域）的梵高原作裁切，
  仅作占位/演示；可执行 `python tools/gen_assets.py` 重新生成。
- 本项目不含任何《永生》本体代码或资源。

## 许可

[Apache-2.0](LICENSE)
