# 梵高双态预览与 QA

本目录对照用户《星夜画师·梵高主题技能特效一体化提示词》建立新验证路径。输出统一放在 `out/starry-vangogh`，不覆盖旧 `starry-cinematic`。全程不启动游戏、不部署、不打开图片，不生成最终发行包。

```powershell
python tools/starry-night/vangogh/preview.py --export
python tools/starry-night/vangogh/preview.py --render --stills --workbench
python tools/starry-night/vangogh/check_workbench.py
```

`--export` 编译真实纯 Java 场景并运行双态几何检查，导出蓝/黄/罗纳河天赋、标准/低配各 341 帧的 float9 三角网格。每份流包含 8 秒入场、8 秒持续、1 秒退场；离线回放的持续时间是采样窗口，不改变服务器实际领域时长。导出前后核对生产输入哈希，拒绝把并行修改时的不一致结果记为固定验证。

`--render` 使用原生产油彩着色器和实际顶点；默认眼高 1.62、pitch0、FOV80。它不创建泛光或场景重光照通道。`--stills` 只保存关键帧供用户查看，不由代理打开。FOV70/80/90、偏心0/.35R/.65R 的 GPU/投影数字只证明技术边界，不能替代主观构图与油画风格验收。

`visual/workbench` 提供蓝黄切换、罗纳河增强、分段进度、质量、FOV与偏心视角，以及完整重播和恢复默认。浏览器验收读取数字像素和 GL 错误，不截图或查看画面。工作台的地形与基础环境是明确的离线代理；声音、真实复杂地形、外部光影及多人应另行核验。
