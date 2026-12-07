# 梵高双态油画渲染与材质（2026-12-07）

本轮以 `工作区/文档/任务提示词/星夜画师-梵高技能特效提示词.md` 为当前视觉规范。亮度来自并置颜料，不启用上一轮白热彗头、后处理泛光或深度重建补光。

- `StarryRenderer` 已移除 `captureAndLight`、`beginEmission`、`endEmission`、`addRig` 和 `resetLights` 调用。历史 Post 类仅保留退出/换世界时释放资源的调用；`StarryRenderSettings` 默认与 reset 均为两个 enabled=false、strength=0。旧 bloom/light 命令移除。
- 原协议 1 的 `receive` 签名保留。新 overload 在末尾附 `boolean yellow, boolean river`，向六参数 `StarryScene` 构造传递。旧心跳会保留同 seed 已收到的黄态/星河元数据；显式 overload 可以刷新风格，清空两档 Scene 缓存，时钟与音频身份保持连续。
- `/starryvfx play` 预览蓝态，`yellow` 预览黄态，`river` 预览强化蓝态；三者都使用生产绘制路径。
- 黄色背景为土耳其蓝晴空，horizon RGB=(.157,.545,.659)，zenith=(.105,.420,.610)。黄色退出时以 `warmth=1-smooth(exit)` 冷却到蓝态底色，再随 viewerStrength 消失。蓝态 horizon=(.043,.106,.227)，zenith=(.055,.090,.205)。不修改天气、世界时间或 options。
- 黄色常态不压缩雾距离，远雾只作轻微蓝青色混合；黄色边缘暗角强度为蓝态的 30%，颜色也是土耳其蓝，避免午后领域被压成午夜。
- `starry_pigment.fsh` 保留连续 `u=2+8*t, v=0..1`。横向脊线、干刷露底及沿程载色全部在整笔坐标上计算，闭合整圈周期为 8。移除自动向白色提升的 crest，暖白必须由几何显式配色；细窄粗糙边缘取代软空气刷边。
- 第三、第四实例继续使用低配 Scene 和低 sprite 预算，保留 ALPHA 画面；不再因为没有 ADDITIVE 而完全消失。

实际生产 GLSL150 在 RTX 4060 离屏上下文编译链接通过。闭环 u=2/10 最大像素差 `8.20e-6`，内幅平均覆盖损失 `16.84%`，alpha 小于 .5 的露底像素 `18.22%`。蓝色色样 RGB 峰值约 `(.164,.401,.831)`、黄色色样约 `(1,.854,.215)`，没有自动白热芯。工具和固定结果位于 `out/starry-oilpaint/pigment/verify_pigment.py` 与 `gpu-evidence.json`。

上述数值验证支持材质连续性、覆盖和色阶范围，不代表主观美术已确认。没有直接查看图片、生成图片、启动 Minecraft、部署或推送。
