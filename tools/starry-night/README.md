# 星夜画师特效工具

此目录保留 2026-12-07 各阶段的生成、检查、导出与工作台源码。生产实现以 `src/main/` 为准；历史脚本可能依赖对应阶段的 `out/`、候选包、本机测试实例及额外 Python 包，不是全部都能在干净 clone 后直接运行。

| 入口 | 用途与前置条件 |
| --- | --- |
| `../build_local.py` | 当前 full / lab 构建；只用 Python 标准库，详见[构建说明](../../docs/starry-night-vfx/build.md) |
| `repaint/check_network.py` | 用成功 full 构建的真实 classpath 检查打击 / 领域封包，和指定旧包对照原通道 |
| `PaintNetworkChecks.java`、`StarryNetworkChecks.java` | 真实 FriendlyByteBuf 编解码、非法载荷与客户端隔离 |
| `easter/EasterChecks.java` | 生产概率选择器、24 种图片 / 配色 / 天赋 / 停止封包组合与非法值 |
| `enclosure/LandscapeEdgeChecks.java`、`TerrainChecks.java` | 网格边界、地形投影与 UV 检查 |
| `easter/check.py`、`enclosure/check_canvas.py` | 生产 GLSL 检查；需 numpy、Pillow、moderngl、本地 OpenGL，部分检查需已有导出场景 / ffmpeg |
| `enclosure/preview.py`、`workbench.js`、`index.html` | 末轮画布对应的独立 GPU 预览与浏览器工作台；需准备场景导出及 HTTP 服务 |
| `run_native.py`、`../native-src/` | 独立 Forge 原生测试 mod；绑定既有隔离实例、配置和锁，使用前逐项适配 |
| `generate_brush_atlas.py`、`generate_audio.py` | 程序笔触与合成音效生成，运行前检查输出路径 |
| `repaint/`、`material/`、`easter/` 中的生图脚本 | 历史素材生成记录；需要用户明确要求、供应商配置及参考素材，可能产生计费 |
| `depth/`、`terrain/`、`material/`、`vangogh/`、其他 `package*.py` | 对应阶段的检查、打包、录像与工作台历史 |

构建和验收不需要重新生成油画。现有生图脚本保留提示词与单次提交记录逻辑，无内嵌凭据；它们读取本机 CCS 配置，不能把不存在的历史剪贴板路径或作者电脑路径当作公共输入。

未被生产代码使用的四张旧油画源图与 `brush_atlas.png` 不随当前仓库发布，原件留在制作者本机。需要它们的历史 GPU / 导出工具必须自行准备对应阶段输入；当前 full / lab 构建直接使用已发布的最终油彩图集。

原生探针会暂装测试 mod、修改并保存测试世界。先配置自己的隔离实例和锁，再显式选择 `--run`；默认准备模式不启动游戏。不要把脚本默认路径改成正在游玩的正式实例。

当前与历史结论的对应关系见 [特效说明](../../docs/starry-night-vfx/README.md) 和 [协作合并说明](../../docs/collaboration-20261207.md)。
