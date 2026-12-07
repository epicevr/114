# 星夜画师：油画特效

当前实现包含星夜 / 向日葵双态领域、色斑和引爆反馈，以及奶娃油画彩蛋。目标环境为 Minecraft 1.20.1、Forge 47.4.23、Java 17。生产代码、GLSL、运行素材和独立测试探针源码均在仓库中。

## 当前功能

蓝域以 160 tick 展开连续油画天幕、双涡星月、柏树与村落；黄域使用花冠、麦浪、群鸦和暖色云流。两态保留全周覆盖、持续流动和分层退场。当前画风使用油彩与点彩笔触，旧版电影方案中的白热核心、彗星和默认 bloom 已退出当前默认表现。

地面根据实际碰撞顶面裁切并保留 UV，合并同高面；跳跃时冻结画布高度。地形缓存、坡面采样、三级 mip / 三线性和可用时的各向异性过滤用于稳定移动表现。画布在地形之后、实体之前提交，覆盖高墙与外围，同时保留近处真实顶面。连续天幕采样及网格外露边渐隐修正了接缝与远坡直切。

服务端同步色斑层数与存续、暗 / 光引爆、自画像和咖啡座反馈。领域状态按服务器隔离，观察者离开后可恢复同一个领域状态；停止、断线、换维度与服务器退出具有相应清理路径。

## 奶娃油画彩蛋

每次成功释放领域独立抽取一次 10% 概率，被拒绝的重复施法不抽取。夜晚选绿眼站姿，白天选仰头大笑，结果在本次领域内固定，与颜料选择的蓝黄形态独立。观察者共享同一结果，刷新或重入不重新抽取。

图片由生产 Shader 在头顶圆形区域渐显，随领域结束淡出。当前图片位于 `textures/vfx/easter/`，来源与尺寸见 [素材说明](assets.md)。

| 命令 | 作用 |
| --- | --- |
| `/starryvfx play` | 本地领域预览 |
| `/starryvfx easter night` | 站姿油画与蓝域 |
| `/starryvfx easter day` | 大笑油画与黄域 |
| `/starryvfx stop` | 淡出结束 |
| `/starryvfx quality low` / `standard` | 切换画质 |
| `/starryvfx brightness 1` / `speed 1` | 调整会话内亮度与本地预览速度 |
| `/starryvfx reset` / `status` | 恢复默认 / 查看状态 |

预览最长 1200 tick，约 2.7 秒开始显示油画、4.5 秒完全展开。朝向在输入命令时固定。命令只预览视觉，不改变职业、颜料、世界时间或伤害。

## 实现索引

| 文件 | 职责 |
| --- | --- |
| `vfx/PaintedDomain.java`、`OilBrush.java` | 当前双态油画领域与笔触几何 |
| `vfx/GroundProjection.java` | 真实顶面投影、裁切与 UV |
| `vfx/PaintCombatScene.java` | 色斑、引爆及天赋反馈 |
| `vfx/EasterPortrait.java` | 生产概率选择器与昼夜图片选择 |
| `client/vfx/StarryRenderer.java` | 世界绘制、实例管理、预览命令 |
| `client/vfx/StarryRenderer.java` 中的 `GroundCache` | 地形采样与缓存 |
| `client/vfx/StarryDomainCanvas.java` | 深度保持的领域覆盖与天顶油画 |
| `client/vfx/StarryPaintTexture.java` | 纹理与过滤 |
| `client/vfx/StarryPigmentShader.java` | 油彩材质 |
| `DomainPaintNetwork.java`、`PaintVfxNetwork.java` | 新增领域 / 打击同步 |
| `StarryVfxNetwork.java`、`VgDomain.java`、`VgEvents.java` | 原演出通道、服务端挂钩与生命周期 |

路径相对于 `src/main/java/com/immortaladdon/vangogh/`。显示使用动态网格，不生成 Display 实体；最多保留 4 个领域实例，按距离、质量与提交耗时简化。预算以实际阶段测量为准，不能把早期纹理尺寸或顶点预算当作当前限制。

## 构建、协议与验收

- [构建说明](build.md)：full / lab 的依赖、参数和产物。
- [协作合并说明](../collaboration-20261207.md)：合并范围、最新固定包、验证证据与限制。
- [工具说明](../../tools/starry-night/README.md)：当前专项检查与历史实验的边界。

`main`、`starry_vfx` 协议保持 1，`paint_vfx` 为 1，`domain_paint` 为 **2**。联机双端同步更新；缺省视觉通道的兼容判断不意味着旧版声明的通道能解码新封包。

最终固定 full 包通过 Java17 构建、真实封包检查、生产 Shader 以及隔离 Forge 原生运行；2421 帧、1482 领域有效帧、304 打击帧，GL 错误 0，正常保存退出。原生四阶段图片由独立测试 mod 注入，四次自然抽取均未命中；自然命中率不由这四次运行证明。远程多人、第三方光影和全部多领域叠加尚未实测。

## 历史制作记录

下列文件保留对应阶段的设计、失败尝试和测量；旧记录中的“未推送”、本机路径与回放地址按原时点阅读：

- [早期电影演出说明](legacy-cinematic.md)、[本机构建与原生验收过程](local-build-history.md)。
- [油彩场景重建](rebuild-delivery.md)、[梵高双态重构](vangogh-delivery.md)、[全套精修](refinement-verified.md)。
- [生图油画重制](repaint-verified.md)、[全周覆盖与纵深](depth-verified.md)。
- [地形与跳跃修复](terrain-verified.md)、[移动过滤与完整贴图](material-verified.md)、[连续天幕与遮挡](enclosure-verified.md)。
