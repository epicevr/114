# 星夜降临 · 光与颜料工作台

2026-12-07 cinematic 版。新的输出目录为 `out/starry-cinematic/visual/workbench`，不覆盖上一轮。

默认标准画质、油彩材质开启、中心眼高1.62、水平视角0、仰角0、FOV90。发光核心开启且强度1，bloom开启且强度0.65，局部受光开启且强度0.7。恢复默认会同时还原镜头、完整时间线、质量和这些参数。支持17秒完整默认回放、暂停/停止/重播、五阶段定位、低配以及0.35R/0.65R偏心观看。

网格和四灯位置来自实际Java Scene/Sky/Landscape/StarryLightRig。油彩与post VSH/FSH直接复制生产资源，仅替换WebGL2版本和精度声明；shader-manifest.json保留原始文件SHA。

顺序与生产一致：世界代理和opaque/alpha → 复制color/depth → 深度重建局部受光 → 正常additive → 仅additive发光目标 → 半分辨率RGBA16F/四分之一分辨率双向高斯模糊 → bloom叠加。世界颜色不进入bloom输入。关闭bloom保留核心；关闭局部受光保留发光与bloom；关闭发光也清空bloom来源。

```powershell
python tools/starry-night/preview_gpu.py --export --render --audio --workbench
python -m http.server 8775 --bind 127.0.0.1 --directory out/starry-cinematic/visual/workbench
```

打开 http://127.0.0.1:8775 。需要WebGL2及浮点颜色目标扩展，必须使用本地HTTP。完整网格文件用于离线回放；游戏按帧生成网格，不加载这些回放数据。

新检查入口：`python tools/starry-night/check_cinematic.py` 验证生产材质/深度灯光/bloom/平视焦点；`python tools/starry-night/workbench/check_cinematic.py` 自动启动临时本地HTTP并检查默认、双画质、五阶段/三镜位、独立开关、恢复默认和完整回放。测试只读取数值，不直接查看图片。

地形与基础天空是预览代理；实际受光按代理深度计算，不代表真实复杂Minecraft地形、雾效或真实方块光照更新。GPU/WebGL2通过不能证明主观美术已经达到用户要求，也不能代替Forge注册/重载、第三方shader pack或多人验证。

本轮网格文件：标准 gzip 78,912,851 字节、解压 477,269,620 字节；低配 gzip 40,448,144 字节、解压 242,570,284 字节。游戏实时生成网格，不加载这些离线数据。

本机现有服务入口：http://127.0.0.1:8774/cinematic/ 。
