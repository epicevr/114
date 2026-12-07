# 星月天空与彗星星河：高潮与连续笔势重做

2026-12-07。本轮继续修改 `vfx/StarrySky.java`，落实 `minecraft-cinematic-skill-vfx` 的“先定高潮画面、强光有细核与色层、高潮停留后回落、受光跟随同一事件”及大型特效参考。上一版 `sky-rebuild.md` 作为旧检查点保留，当前默认和时间定义以本文及生产代码为准。

本轮没有直接查看图片、生图、启动游戏、部署或推送。数值与源码检查不能证明用户主观美术已经满意，成片、bloom 和地表受光由主流程继续集成验证。

## 平视构图先校正

独立审查计算出旧月牙在 R12、eye=1.62、pitch=0 时只有 9.29% 投影可见，70/80FOV 完全画外，旧主涡尖端也贴住顶边。新主卷中心降为方位 `-.47` / 仰角 `.46rad`，主卷垂直展开系数缩为 `.36`；月牙直接使用 `StarryLightRig.MOON_AZ=.52`、`MOON_EL=.45`、`MOON_RADIUS=1.365`，灯心与实际画面同源。

审查代理对真实月牙网格裁剪确认，新月牙在平视 70/80/90FOV 均 100% 留在视口内；主涡实际尖端 NDC y 分别约 `.714/.596/.500`。这修正了原先靠预览抬头才显露焦点的问题。

## 长笔势、实际截面与两次峰值

主涡现在用一笔长 S 流势接入内卷。整条原始曲线的前 16% 是三次贝塞尔，接入点的位置与切线和后续卷曲一致。78–100tick 连续收拢并转卷，宽载色、肩部和暖色压力边采用不同长短。曲线横向从三带改成五带，中央沿实际径向凸出 `width*.22*(1-cross²)`，形成几何截面，再用连续有向笔纹表现颜料负载。画面方向由真实曲线、共享截面和长笔决定，稀疏碎笔只作补充。

| 事件 | 公共时序 | 几何与颜色响应 |
| --- | --- | --- |
| 天空起势 | 53–98tick 绘入 | 长 S 连到主卷，先有宽冷色承载，再补暖色压力边 |
| 第一次冷暖峰 | 76–86tick 升，86–92tick 停，92–106tick 退 | 主卷转冷亮蓝，暖边增强，移动笔尖与月牙细边、主星细芯接近白热 |
| 星河领画 | 120–156tick | 暖白彗头沿实际闭合河轴画出全周，后接有限长度的金色尾与细白芯 |
| 第二次暖峰 | 146–151tick 升，151–159tick 停，159–177tick 退 | 8tick 停留；彗尾宽度、近白细核和同位置灯阵增强 |
| 持续段 | 177tick 后 | 河体回落至峰值的 58%，低亮闭合底轨、前主亮弧和较弱后弧仍保留；彗头缓行 |

两组峰值直接调用 `StarryLightRig.skyPulse/riverPulse`。`riverStrength(age)=.58+.42*riverPulse(age)`；细核负责实际 bloom 的输入，不用更多光晕 sprite 假装后处理。彗尾只有 `.075–.11` 圈，沿真实河轴收尖，不把整环设成常亮细线。少量星尘有明确沿主卷输送的运动，全场景 sprite 检查峰值从上一轮 561 降至 176，减少约 68.6%。

## 彗头、领画与灯核共用轨道

`StarrySky.cometPoint(age,radius,out)` 直接调用实际 `riverAxisPoint`；`StarryLightRig.comet` 只在该位置外施加 yaw，4 灯阵的彗头灯也调用这同一位置。河轴周期起伏、三次截面螺旋与小半径眼线抬升继续保留。

本轮审查另发现原 head 在 151–159tick 的高潮实际回到背面 seam。现将整个领画事件的公共起点设为 `RIVER_PAINT_ORIGIN=.5+.38/TAU`，河体揭示、彗头与短尾同时使用这个起点。`cometParameter(age)=RIVER_PAINT_ORIGIN+StarryLightRig.riverHead(age)` 是唯一实际相位接口；高潮实际方位约 `.04–.41rad`，在前主亮弧，灯核同步跟随。不是只把灯移到前面。

保留 `riverPoint/riverEndpoint/riverLight` 审计接口。新增 `focusPoint(scene,id,out)`：0 返回实际主卷末端，1 返回同源月心，2 返回实际彗头，全部为未施加 yaw 的场景局部位置。检查彗头时须使用 `cometParameter`，不能把尚未加起点的 `Rig.riverHead` 直接当作真实河轴参数。

## 连续 UV 协议

所有长颜料曲线和长 additive 细核都使用 atlas 6 的方向笔势编码，最终顶点 UV 直接覆写：

```text
u = 2 + 8 * originalStrokeParameter
v = (cross + 1) / 2
```

天空保持原始整条曲线参数；星河减去公共领画起点，使一整周 u 从 2 连续走到 10。短尾跨 0 时只加整数 turn，保持 u 大于 1.5 且单调，不随细分、每个 quad 或揭示末端重置。五条横带共享相同截面坐标与连续 UV。

生产 pigment shader 和 emission shader 对 `u>1.5` 使用同源方向笔纹与 alpha，避免光核与颜料轮廓不一致。星芒、独立光晕 sprite 与月牙细 rim 继续使用原图集；atlas 5 仍为背景白点承载。这些新 UV 超出 0..1 是明确协议，旧的全 UV 归一化断言不适用于 atlas 6。

## 本轮专项证据

使用 `D:/java17/bin/javac.exe -encoding UTF-8` 直接编译实际生产 Scene、Sky、Landscape、LightRig 与专用夹具通过。夹具与结果在 `out/sky-cinematic-check/SkyCinematicCheck.java`、`out/sky-cinematic-check/result.txt`：

```text
PASS cinematicChecks=132836 standardPeak=52440 lowPeak=26412 sprites=176
```

本轮仅检查新时序、方向 UV、凸起截面、镜头焦点和共享轨道，没有重复旧大规模无关断言。具体包含不同细分的同 UV 共享位置、揭示子段不重置 u、跨 0 短尾材质标志、additive 长芯同协议、实际凸面、8tick 峰值停留、58% 持续强度、真实彗头/Rig 灯核/实际河轴逐位置一致，以及高潮正 camera depth 与平视视口范围。

上述数值是本次生产组件检查点，其他代理继续修改组件后以最终集成验收为准。真实后处理、深度重建受光、默认 GPU 连续回放和工作台由主流程接续；仍未替代用户对实际画面的审美确认。
