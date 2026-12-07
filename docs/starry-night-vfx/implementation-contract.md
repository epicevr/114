# 星夜降临 VFX 实施接口（2026-12-07）

场景主形已由最新[场景与油彩重建](rebuild-delivery.md)替代：Scene 委托 Sky/Landscape，接入专用油彩 shader 与透明排序。公开接口继续有效，早期屋数、旧 type3 轨迹和平面地景以最新组件为准。

目标：Forge 1.20.1 / Java17 / SRG 名字。8 秒（160 tick）六幕入场 → idle → 20 tick 退场。无外置光影，保留玩法。框架缺失时独立 lab JAR 使用相同 VFX 源码，完整职业包另行构建。

## 分工边界

- `vfx/StarryScene.java`：纯 Java 数学、时间表、可复用动态几何，CPU 验证/网格导出；不引用 MC。
- `client/vfx/StarryRenderer.java`：实际 Forge 世界绘制与地形采样，客户端命令、实例与生命周期。
- `client/vfx/StarryAtmosphere.java`：雾色/距离、暗角、声音、选定环境声音压低；无持久设置修改。
- `StarryVfxNetwork.java` + `VgDomain/VgEvents`：服务端开始/状态/结束同步与逻辑世界隔离；原 Pigment 协议保留。
- `tools/build_local.py` + `tools/lab-src`：本机构建完整包或独立 VFX lab；实际 API 查 javap，不使用伪框架发行。
- 主代理：视觉资源、可播放预览、集成与最终验证/交付。

## 共享类契约（不改变签名，新增接口先沟通）

包 `com.immortaladdon.vangogh.vfx`。

```java
public final class StarryScene {
    public static final int INTRO_TICKS = 160;
    public static final int EXIT_TICKS = 20;
    public static final int MAX_PARTICLES = 2400;
    public static final int STRIDE = 9; // x,y,z,u,v,r,g,b,a (float)
    public static final int SOLID = 0, ALPHA = 1, ADDITIVE = 2;
    public interface Ground { double height(double x, double z); } // local x,z -> local surface Y
    public static final class Mesh {
        public float[] vertices;
        public int vertexCount;
        // triangles only, CCW, no indices. Geometry may be two-sided in renderer.
    }
    public static final class Frame {
        public Mesh solid, alpha, additive;
        public int particleCount;
        public float enclosure, vignette, ducking;
        public String phase;
    }
    public StarryScene(long seed, double radius, float yawDegrees, boolean lowQuality);
    public Frame update(double ageTicks, double exitProgress, Ground ground);
}
```

`update` 的位置为施法者脚底中心局部坐标，东=+X，上=+Y，南=+Z；yaw 为原版角度（0 面向+Z，90 面向-X）。半径 12 默认。动态网格循环复用 float 数组，Ground 由运行端缓存采样，不允许每顶点触发世界 raycast。入口强度/阶段缓动为 ageTicks，exitProgress=0 正常，0→1 退场。星夜采用大尺度完整主形，前向水平视野不铺不透明球壳；星河有高度变化且沿切线。

统一纹理：`vangogh:textures/vfx/brush_atlas.png` 256×256，四象限：左上 brush（UV 0..0.5,0..0.5），右上长条 stroke（0.5..1,0..0.5），左下 star（0..0.5,0.5..1），右下柔光（0.5..1,0.5..1）。右下角 4×4 为纯白不透明，solid UV 使用 (0.992,0.992)。颜色全由顶点 tint 控制。

包 `com.immortaladdon.vangogh.client.vfx`。

```java
public final class StarryRenderer {
    public static void receive(java.util.UUID caster, long seed, double x, double y, double z,
        float yaw, float radius, int ageTicks, int durationTicks, boolean stop);
    public static float atmosphere(); // 0..1 viewer-local composite
    public static float vignette();
    public static float ducking();
    public static float viewerStrength(); // distance and exit envelope, independent of enclosure
    public static Object viewerIdentity(); // stable caster+seed value; preview uses fresh identity
    public static double localAgeTicks(); // -1 inactive
    public static void clear();
}
public final class StarryAtmosphere {
    public static void tick(double ageTicks, float strength);
    public static void clear();
}
```

客户端事件订阅 `@Mod.EventBusSubscriber(modid="vangogh", value=Dist.CLIENT)`；lab 同 modid，故禁止与完整职业包同时装。`StarryRenderer` clientTick END 更新生命周期并调用 Atmosphere.tick；退出/换维度清理调用 Atmosphere.clear。网络接收在 enqueueWork 内进行且 DistExecutor 隔离客户端类。Renderer 使用 client render age 插值；迟到状态包不能重播入场音频。最大近距完整实例2，总实例4，超出裁剪；预算跨实例记录。`AFTER_SKY` 使用同一 viewerStrength 绘制角度夜色背景，0–24tick 渐入；雾与环境声音亦在0–24tick推进，独立于稍后展开的enclosure。主几何在 `AFTER_PARTICLES` 绘制，GUI暗角在Post绘制并恢复实际传入GL状态。

网络独立通道 `vangogh:starry_vfx` 协议1，payload 携带caster UUID、seed、锚点、施法朝向、实际半径、已过tick、总寿命、stop。服务端仅在蓝色领域开启时分发、每20tick校正/补入范围、结束发送stop；新进入者从 age 恢复。服务端保持统一 world ticks，客户端渲染平滑补帧。保留 `VgNetwork` 原协议。

预览控制命令由 renderer 注册客户端命令 `/starryvfx play`、`stop`、`quality standard|low`。所有触发保持在本地，不更改职业/存档。参数可以进一步通过配置预设公开。

## 范围与证据

用户本轮要求不直接看图片；以连续播放数据与几何/数值检查验证，主观美术验收明确待用户确认。纯Java和离线GPU/浏览器预览、Forge编译、实际游戏、OptiFine/Oculus分别记录。没有框架的lab验证不得宣称完整职业技能已验收。不启动或改写正式存档。测试快照最多2，优先复用现有可用实例，若占用则等待。

## 全周油画重构契约

星河 type3 必须周期闭合：t=0/1 的位置、切线和宽度逐float位一致；reveal完成后闭合处的星点透明度恢复正常。天空、山地、星河在24个水平扇区都保留主形；160–320tick持续段不消失。山地三层全周、村落22/34栋使用切线绘画平面与三角屋脊，禁止重新引入box阶梯堆叠。标准/低配均覆盖后方；低配半径12的整场上限40000顶点。大半径标准地表采用2格采样，控制固定mesh容量。接口、网络协议和技能数值不变。
