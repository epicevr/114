package com.immortaladdon.vangogh.client.vfx;

import com.immortaladdon.vangogh.vfx.StarryScene;
import com.immortaladdon.vangogh.vfx.GroundProjection;
import net.minecraft.world.phys.AABB;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Real Forge 47 world renderer. All mutable state belongs to the client thread. */
@Mod.EventBusSubscriber(modid = "vangogh", value = Dist.CLIENT)
public final class StarryRenderer {
    private static final ResourceLocation ATLAS = new ResourceLocation("vangogh", "textures/vfx/oil_atlas.png");
    private static final Map<UUID, Instance> INSTANCES = new LinkedHashMap<>();
    private static final Map<UUID, Tombstone> FINISHED = new HashMap<>();
    private static final ArrayList<Instance> VISIBLE = new ArrayList<>(4);
    private static final BufferBuilder BUFFER = new BufferBuilder(2 * 1024 * 1024);
    private static final StarryAlphaOrder ALPHA_ORDER = new StarryAlphaOrder();
    private static final float[] SKY_BACKDROP = skyBackdrop();
    private static final float[] YELLOW_BACKDROP = yellowBackdrop();
    private static ClientLevel level;
    private static long clock, lowUntil;
    private static float partial, atmosphere, vignette, ducking, viewerStrength;
    private static boolean viewerYellow;
    private static float viewerCooling;
    private static Object viewerIdentity;
    private static double localAge = -1, frameMillis;
    private static int particles, vertices, rays;
    private StarryRenderer() { }

    /** Called by the packet's enqueueWork, after DistExecutor has selected the client. */
    public static void receive(UUID caster, long seed, double x, double y, double z,
                               float yaw, float radius, int ageTicks, int durationTicks, boolean stop) {
        Instance existing = Minecraft.m_91087_().f_91073_ == level ? INSTANCES.get(caster) : null;
        boolean known = existing != null && existing.seed == seed;
        // Protocol-1 heartbeats carry no palette/talent metadata. A sidecar already received
        // for this cast remains authoritative when an older heartbeat follows it.
        receive(caster, seed, x, y, z, yaw, radius, ageTicks, durationTicks, stop,
                known && existing.yellow, known && existing.river);
    }

    /** Optional visual metadata; the protocol-1 entry point above keeps its original signature. */
    public static void receive(UUID caster, long seed, double x, double y, double z,
                               float yaw, float radius, int ageTicks, int durationTicks, boolean stop,
                               boolean yellow, boolean river) {
        Instance existing = Minecraft.m_91087_().f_91073_ == level ? INSTANCES.get(caster) : null;
        receive(caster,seed,x,y,z,yaw,radius,ageTicks,durationTicks,stop,yellow,river,
                existing != null && existing.seed == seed ? existing.portrait : 0);
    }

    /** The server's one-off result survives old-channel heartbeats and visibility re-entry. */
    public static void receive(UUID caster, long seed, double x, double y, double z,
                               float yaw, float radius, int ageTicks, int durationTicks, boolean stop,
                               boolean yellow, boolean river, int portrait) {
        if (!com.immortaladdon.vangogh.vfx.EasterPortrait.valid(portrait)) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ == null || caster == null || !Double.isFinite(x) || !Double.isFinite(y)
                || !Double.isFinite(z) || !Float.isFinite(yaw) || !Float.isFinite(radius)) return;
        adoptLevel(mc.f_91073_);
        Instance old = INSTANCES.get(caster);
        if (stop) {
            if (old != null && old.seed == seed) old.stop();
            remember(caster, seed);
            return;
        }
        Tombstone done = FINISHED.get(caster);
        if (done != null && done.seed == seed) return;
        int duration = Math.max(20, Math.min(72000, durationTicks));
        int age = Math.max(0, Math.min(duration, ageTicks));
        if (age >= duration) { remember(caster, seed); return; }
        float safeRadius = Math.max(4, Math.min(40, radius));
        if (old != null && old.seed == seed) {
            // Corrections may advance the clock, but never rewind phases or replay entrance cues.
            old.age = Math.max(old.age, age);
            old.duration = duration;
            old.style(yellow, river);
            old.portrait = portrait;
            old.packetX = x; old.packetY = y; old.packetZ = z;
            old.lastPacket = clock;
            if (!old.terminal && old.distance(mc) <= square(StarryRenderSettings.MAX_DISTANCE)) old.exitClock = -1;
            return;
        }
        if (distanceSquared(mc, x, y, z) > square(StarryRenderSettings.MAX_DISTANCE)) return;
        if (INSTANCES.size() >= StarryRenderSettings.MAX_INSTANCES && old == null) {
            Instance farthest = INSTANCES.values().stream().max(Comparator.comparingDouble(i -> i.distance(mc))).orElse(null);
            if (farthest == null || farthest.distance(mc) <= distanceSquared(mc, x, y, z)) return;
            INSTANCES.remove(farthest.caster);
        }
        Instance created = new Instance(caster, seed, x, y, z, yaw, safeRadius, age, duration, false, yellow, river);
        created.portrait = portrait;
        INSTANCES.put(caster, created);
    }

    public static float atmosphere() { return atmosphere; }
    public static float vignette() { return vignette; }
    public static float ducking() { return ducking; }
    /** Dominant viewer's proximity times explicit exit fade, independent of scene art formulas. */
    public static float viewerStrength() { return viewerStrength; }
    /** Stable value identity across distance culling/re-entry of the same server cast. */
    public static Object viewerIdentity() { return viewerIdentity; }
    public static double localAgeTicks() { return localAge; }
    public static boolean viewerYellow() { return viewerYellow; }
    /** Yellow paint cools to Prussian blue during its exit, then the whole enclosure fades. */
    public static float viewerCooling() { return viewerCooling; }

    public static void clear() {
        INSTANCES.clear(); FINISHED.clear(); VISIBLE.clear();
        atmosphere = vignette = ducking = partial = viewerStrength = 0;
        viewerIdentity = null;
        viewerYellow = false; viewerCooling = 0;
        localAge = -1; particles = vertices = rays = 0;
        level = null;
        StarryAtmosphere.clear();
        StarryPostProcess.clear();
        StarryDomainCanvas.clear();
    }

    private static void adoptLevel(ClientLevel current) {
        if (level != current) { clear(); level = current; }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ == null || mc.f_91074_ == null || !mc.f_91074_.m_6084_()) {
            if (level != null || !INSTANCES.isEmpty()) clear();
            return;
        }
        adoptLevel(mc.f_91073_);
        if (mc.m_91104_()) return; // Integrated-server pause freezes age, exit and audio together.
        clock++;
        FINISHED.entrySet().removeIf(e -> clock - e.getValue().tick > 1200);
        rays = 0;
        Iterator<Instance> iterator = INSTANCES.values().iterator();
        while (iterator.hasNext()) {
            Instance i = iterator.next();
            Player caster = level.m_46003_(i.caster);
            i.tickAnchor(caster);
            if (caster != null) {
                i.seenCaster = true;
                if (!caster.m_6084_()) i.stop();
            } else if (i.seenCaster) i.stop(false); // Entity tracking loss is not proof of a terminal cast.
            if (i.distance(mc) > square(StarryRenderSettings.MAX_DISTANCE + 16)) i.stop(false);
            if (!i.preview && clock - i.lastPacket > 100) i.stop(false);
            i.age += i.preview ? StarryRenderSettings.previewSpeed : 1.0;
            if (i.age >= i.duration) i.stop();
            if (i.exitClock >= 0 && clock - i.exitClock >= StarryScene.EXIT_TICKS) {
                iterator.remove();
                if (i.terminal) remember(i.caster, i.seed);
                continue;
            }
        }
        if (INSTANCES.isEmpty() && StarryPostProcess.ownedWidth() > 0) StarryPostProcess.clear();
        if (INSTANCES.isEmpty() && StarryDomainCanvas.allocated()) StarryDomainCanvas.clear();
        int per = Math.max(1, StarryRenderSettings.GROUND_RAYS_PER_TICK / Math.max(1, INSTANCES.size()));
        for (Instance i : INSTANCES.values()) {
            if (i.distance(mc) <= square(i.radius * 2.4 + 12)) {
                rays += i.ground.sample(level, i, per);
            }
        }
        composite(mc, 0);
        StarryAtmosphere.tick(localAge, atmosphere);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        boolean sky = event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY;
        boolean terrain = event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS;
        boolean groundPass = event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES;
        if ((!sky && !terrain && !groundPass) || INSTANCES.isEmpty()) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ != level || mc.f_91074_ == null) { clear(); return; }
        if (!mc.m_91104_()) partial = event.getPartialTick();
        if (sky) {
            composite(mc, partial);
            renderBackdrop(event);
            return;
        }
        if(groundPass){renderGround(event);return;}
        long start = System.nanoTime();
        VISIBLE.clear();
        for (Instance i : INSTANCES.values()) {
            i.renderAnchor(partial);
            if (i.distance(mc) <= square(StarryRenderSettings.MAX_DISTANCE)) VISIBLE.add(i);
        }
        VISIBLE.sort(Comparator.comparingDouble(i -> i.distance(mc)));
        particles = vertices = 0;
        boolean low = StarryRenderSettings.lowQuality || clock < lowUntil;
        int full = Math.min(StarryRenderSettings.FULL_INSTANCES, VISIBLE.size());
        for (int n = 0; n < VISIBLE.size(); n++) {
            Instance i = VISIBLE.get(n);
            i.simplified = n >= full;
            boolean instanceLow = low || i.simplified || i.distance(mc) > square(i.radius * 2 + 12);
            if (i.scene == null || i.low != instanceLow) {
                if (instanceLow) {
                    if (i.lowScene == null) i.lowScene = new StarryScene(i.seed, i.radius, i.yaw, true, i.yellow, i.river);
                    i.scene = i.lowScene;
                } else {
                    if (i.standardScene == null) i.standardScene = new StarryScene(i.seed, i.radius, i.yaw, false, i.yellow, i.river);
                    i.scene = i.standardScene;
                }
                i.low = instanceLow;
            }
            int budget = i.simplified ? 100 : (VISIBLE.size() == 1 ? 2400 : (low ? 850 : 1300));
            budget = Math.min(budget, StarryRenderSettings.PARTICLE_BUDGET - particles);
            i.scene.setParticleBudget(Math.max(0, budget));
            i.frame = i.scene.update(i.age + partial * (i.preview ? StarryRenderSettings.previewSpeed : 1), i.exitProgress(partial), i.ground);
            particles += i.frame.particleCount;
        }
        composite(mc, partial);
        Vec3 camera = event.getCamera().m_90583_();
        Matrix4f matrix = event.getPoseStack().m_85850_().m_252922_();
        SavedState state = new SavedState();
        try {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::m_172820_); // POSITION_TEX_COLOR, verified against local SRG.
            RenderSystem.setShaderTexture(0, ATLAS);
            StarryPaintTexture.prepare(ATLAS);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
            StarryPigmentShader.prepareView(matrix);
            // Terrain has finished its opaque/cutout passes; entities have not been
            // drawn yet. Paint the domain over walls without covering combat actors.
            for(Instance i:VISIBLE)if(i.identity.equals(viewerIdentity)){
                StarryDomainCanvas.draw(matrix,i.renderX-camera.f_82479_,i.renderY-camera.f_82480_,
                    i.renderZ-camera.f_82481_,i.radius,i.yaw,i.age+partial,i.exitProgress(partial),viewerStrength,i.yellow,i.portrait);
                break;
            }
            RenderSystem.setShaderTexture(0,ATLAS);
            StarryPaintTexture.prepare(ATLAS);
            RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.depthMask(false);
            for(int n=VISIBLE.size()-1;n>=0;n--){
                Instance i=VISIBLE.get(n);
                if(i.identity.equals(viewerIdentity)&&viewerStrength>0)RenderSystem.disableDepthTest();
                else RenderSystem.enableDepthTest();
                StarryScene.Mesh mesh=i.frame.alpha;
                draw(mesh,i.frame.groundEnd,mesh.vertexCount-i.frame.groundEnd,matrix,
                    i.renderX-camera.f_82479_,i.renderY-camera.f_82480_,i.renderZ-camera.f_82481_,StarryScene.ALPHA,true);
            }
        } finally {
            if (BUFFER.m_85732_()) BUFFER.m_231175_().m_231200_();
            state.restore();
        }
        frameMillis = frameMillis * .9 + (System.nanoTime() - start) / 1_000_000.0 * .1;
        if (frameMillis > 7) lowUntil = clock + 160;
    }

    /** Real collision-top decals keep the original terrain/entity depth after particles. */
    private static void renderGround(RenderLevelStageEvent event){
        Vec3 camera=event.getCamera().m_90583_();
        Matrix4f matrix=event.getPoseStack().m_85850_().m_252922_();
        SavedState state=new SavedState();
        try{
            RenderSystem.enableDepthTest();RenderSystem.depthFunc(GL11.GL_LEQUAL);RenderSystem.depthMask(false);
            RenderSystem.disableCull();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
            RenderSystem.blendEquation(GL14.GL_FUNC_ADD);RenderSystem.setShaderTexture(0,ATLAS);
            StarryPaintTexture.prepare(ATLAS);RenderSystem.setShaderColor(1,1,1,1);
            StarryPigmentShader.prepareView(matrix);
            for(int n=VISIBLE.size()-1;n>=0;n--){
                Instance i=VISIBLE.get(n);
                if(i.frame!=null){
                    draw(i.frame.alpha,i.frame.skyEnd,i.frame.groundEnd-i.frame.skyEnd,matrix,
                        i.renderX-camera.f_82479_,i.renderY-camera.f_82480_,i.renderZ-camera.f_82481_,StarryScene.ALPHA,false);
                }
            }
        } finally {
            if (BUFFER.m_85732_()) BUFFER.m_231175_().m_231200_();
            state.restore();
        }
    }

    /** Sky-only background: terrain/entities render later over it; no world clock/weather edits. */
    private static void renderBackdrop(RenderLevelStageEvent event) {
        if (localAge < 0 || viewerStrength <= 0) return;
        double entry = Math.max(0, Math.min(1, localAge / 24.0));
        float opacity = (float)(.86 * entry * entry * (3 - 2 * entry)) * viewerStrength;
        if (opacity < .0001f) return;
        SavedState state = new SavedState();
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
            RenderSystem.setShader(GameRenderer::m_172820_);
            RenderSystem.setShaderTexture(0, ATLAS);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            Matrix4f view = event.getPoseStack().m_85850_().m_252922_();
            BUFFER.m_166779_(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.f_85819_);
            float warmth = viewerYellow ? 1 - viewerCooling : 0;
            // Constant angular gradient at the camera, without local texture, specular rim or parallax.
            // Radius is projection-safe even at the shortest vanilla view distances; no depth is written.
            for (int p = 0; p < SKY_BACKDROP.length; p += 6) {
                BUFFER.m_252986_(view, SKY_BACKDROP[p], SKY_BACKDROP[p+1], SKY_BACKDROP[p+2])
                        .m_7421_(.992f, .992f)
                        .m_85950_(mix(SKY_BACKDROP[p+3], YELLOW_BACKDROP[p+3], warmth),
                                mix(SKY_BACKDROP[p+4], YELLOW_BACKDROP[p+4], warmth),
                                mix(SKY_BACKDROP[p+5], YELLOW_BACKDROP[p+5], warmth), opacity)
                        .m_5752_();
            }
            BufferUploader.m_231202_(BUFFER.m_231175_());
        } finally {
            if (BUFFER.m_85732_()) BUFFER.m_231175_().m_231200_();
            state.restore();
        }
    }

    private static float[] skyBackdrop() {
        int sectors = 24, rows = 10, cursor = 0;
        float[] mesh = new float[sectors * rows * 6 * 6];
        int[] corners = {0, 1, 2, 0, 2, 3};
        for (int row = 0; row < rows; row++) for (int sector = 0; sector < sectors; sector++) {
            for (int corner : corners) {
                int up = corner >= 2 ? 1 : 0, right = corner == 1 || corner == 2 ? 1 : 0;
                double latitude = -Math.PI / 2 + Math.PI * (row + up) / rows;
                double azimuth = Math.PI * 2 * (sector + right) / sectors;
                double h = Math.sin(latitude), r = Math.cos(latitude) * 32;
                float high = (float)Math.max(0, h);
                mesh[cursor++] = (float)(r * Math.cos(azimuth));
                mesh[cursor++] = (float)(h * 32);
                mesh[cursor++] = (float)(r * Math.sin(azimuth));
                mesh[cursor++] = .043f + (.055f - .043f) * high;
                mesh[cursor++] = .106f + (.090f - .106f) * high;
                mesh[cursor++] = .227f + (.205f - .227f) * high;
            }
        }
        return mesh;
    }

    private static float[] yellowBackdrop() {
        float[] mesh = SKY_BACKDROP.clone();
        for (int p = 0; p < mesh.length; p += 6) {
            float high = Math.max(0, mesh[p+1] / 32);
            mesh[p+3] = mix(.157f, .105f, high);
            mesh[p+4] = mix(.545f, .420f, high);
            mesh[p+5] = mix(.659f, .610f, high);
        }
        return mesh;
    }

    private static void draw(StarryScene.Mesh mesh,int first,int count, Matrix4f view, double dx, double dy, double dz, int pass,boolean sorted) {
        if (mesh == null || count < 3) return;
        StarryPigmentShader.bind(dx, dy, dz, pass);
        BUFFER.m_166779_(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.f_85819_);
        float[] v = mesh.vertices;
        float brightness = pass == StarryScene.SOLID ? 1 : StarryRenderSettings.brightness;
        int[] order = sorted
                ? ALPHA_ORDER.sort(v,first,count, StarryScene.STRIDE, view.m02(), view.m12(), view.m22()) : null;
        for (int vertex = 0; vertex < count; vertex++) {
            int source = order == null ? first+vertex : order[vertex / 3] + vertex % 3;
            int p = source * StarryScene.STRIDE;
            // The world-space subtraction happens in double precision before entering float GPU space.
            BUFFER.m_252986_(view, (float) (dx + v[p]), (float) (dy + v[p+1]), (float) (dz + v[p+2]))
                    .m_7421_(v[p+3], v[p+4])
                    .m_85950_(clamp(v[p+5] * brightness), clamp(v[p+6] * brightness), clamp(v[p+7] * brightness), clamp(v[p+8]))
                    .m_5752_();
        }
        vertices += count;
        BufferUploader.m_231202_(BUFFER.m_231175_());
    }

    private static void composite(Minecraft mc, float p) {
        Object previousIdentity = viewerIdentity;
        atmosphere = vignette = ducking = viewerStrength = 0; localAge = -1;
        viewerIdentity = null;
        viewerYellow = false; viewerCooling = 0;
        double best = -1;
        for (Instance i : INSTANCES.values()) {
            double distance = Math.sqrt(i.distance(mc));
            float weight = clamp((float) ((i.radius + 6 - distance) / 6));
            if (weight <= 0) continue;
            if (i.frame != null) {
                atmosphere = Math.max(atmosphere, i.frame.enclosure * weight);
                vignette = Math.max(vignette, i.frame.vignette * weight);
                ducking = Math.max(ducking, i.frame.ducking * weight);
            }
            double exit = i.exitProgress(p);
            float strength = weight * (float)(1 - exit * exit * (3 - 2 * exit));
            double score = strength + (i.caster.equals(mc.f_91074_.m_20148_()) ? .1 : 0)
                    + (i.identity.equals(previousIdentity) ? .04 : 0);
            if (score > best) {
                best = score; viewerStrength = strength; viewerIdentity = i.identity;
                viewerYellow = i.yellow;
                viewerCooling = i.yellow ? smooth((float) exit) : 0;
                localAge = i.age + p * (i.preview ? StarryRenderSettings.previewSpeed : 1);
            }
        }
    }

    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.m_82127_("starryvfx")
                .then(Commands.m_82127_("play").executes(c -> play()))
                .then(Commands.m_82127_("yellow").executes(c -> play(true, false)))
                .then(Commands.m_82127_("river").executes(c -> play(false, true)))
                .then(Commands.m_82127_("easter")
                        .then(Commands.m_82127_("night").executes(c -> playPortrait(false, 1)))
                        .then(Commands.m_82127_("day").executes(c -> playPortrait(true, 2))))
                .then(Commands.m_82127_("stop").executes(c -> { for (Instance i : INSTANCES.values()) i.stop(); return feedback("星夜退场"); }))
                .then(Commands.m_82127_("reset").executes(c -> {
                    StarryRenderSettings.lowQuality = false;
                    StarryRenderSettings.brightness = 1;
                    StarryRenderSettings.bloomEnabled = StarryRenderSettings.lightEnabled = false;
                    StarryRenderSettings.bloomStrength = StarryRenderSettings.lightStrength = 0;
                    StarryRenderSettings.previewSpeed = 1;
                    lowUntil = 0; frameMillis = 0;
                    return feedback("油画参数已恢复默认：标准画质、颜料亮度1、预览速度1");
                }))
                .then(Commands.m_82127_("quality")
                        .then(Commands.m_82127_("standard").executes(c -> { StarryRenderSettings.lowQuality = false; lowUntil = 0; return feedback("星夜画质：标准（持续超预算会自动降级）"); }))
                        .then(Commands.m_82127_("low").executes(c -> { StarryRenderSettings.lowQuality = true; return feedback("星夜画质：低"); })))
                .then(Commands.m_82127_("brightness").then(Commands.m_82129_("value", DoubleArgumentType.doubleArg(.2, 2))
                        .executes(c -> { StarryRenderSettings.brightness = (float) DoubleArgumentType.getDouble(c, "value"); return feedback("星夜亮度：" + StarryRenderSettings.brightness); })))
                .then(Commands.m_82127_("speed").then(Commands.m_82129_("value", DoubleArgumentType.doubleArg(.1, 3))
                        .executes(c -> { StarryRenderSettings.previewSpeed = DoubleArgumentType.getDouble(c, "value"); return feedback("本地预览速度：" + StarryRenderSettings.previewSpeed); })))
                .then(Commands.m_82127_("status").executes(c -> feedback(String.format(Locale.ROOT,
                        "油画实例 %d/4，完整≤2，粒子 %d/2800，顶点 %d，地形射线 %d/64，CPU提交 %.2fms，画质 %s，阶段 %.1ft，色调 %s",
                        INSTANCES.size(), particles, vertices, rays, frameMillis,
                        StarryRenderSettings.lowQuality || clock < lowUntil ? "low" : "standard", localAge,
                        viewerYellow ? "向日葵" : "星夜")))));
    }

    private static int play() {
        return play(false, false);
    }
    private static int play(boolean yellow, boolean river) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91074_ == null || mc.f_91073_ == null) return feedback("请先进入世界");
        adoptLevel(mc.f_91073_);
        UUID id = mc.f_91074_.m_20148_();
        INSTANCES.remove(id); FINISHED.remove(id);
        if (INSTANCES.size() >= StarryRenderSettings.MAX_INSTANCES) INSTANCES.remove(INSTANCES.keySet().iterator().next());
        INSTANCES.put(id, new Instance(id, 11420261207L, mc.f_91074_.m_20185_(), mc.f_91074_.m_20186_(), mc.f_91074_.m_20189_(),
                mc.f_91074_.m_146908_(), 12, 0, 1200, true, yellow, river));
        return feedback((yellow ? "向日葵" : "星夜") + "：8秒展开后保持；/starryvfx stop 退场。brightness .2..2，speed .1..3 仅影响本地预览。");
    }

    private static int feedback(String text) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91074_ != null) mc.f_91074_.m_213846_(Component.m_237113_(text));
        return 1;
    }

    /** Explicit local art preview only; the real skill always uses the server's 10% roll. */
    private static int playPortrait(boolean yellow, int portrait) {
        int result = play(yellow, false);
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91074_ != null) {
            Instance instance = INSTANCES.get(mc.f_91074_.m_20148_());
            if (instance != null && instance.preview) instance.portrait = portrait;
        }
        return result;
    }

    private static void remember(UUID id, long seed) {
        if (FINISHED.size() >= 64) FINISHED.clear();
        FINISHED.put(id, new Tombstone(seed, clock));
    }

    private static double distanceSquared(Minecraft mc, double x, double y, double z) {
        if (mc.f_91074_ == null) return Double.MAX_VALUE;
        return square(mc.f_91074_.m_20185_() - x) + square(mc.f_91074_.m_20186_() - y) + square(mc.f_91074_.m_20189_() - z);
    }
    private static double square(double x) { return x * x; }
    private static float clamp(float x) { return Math.max(0, Math.min(1, x)); }
    private static float mix(float a, float b, float t) { return a + (b - a) * t; }
    private static float smooth(float x) { x = clamp(x); return x*x*(3-2*x); }
    private record Tombstone(long seed, long tick) { }
    private record CastIdentity(UUID caster, long seed) { }

    private static final class Instance {
        final UUID caster;
        final long seed;
        final float yaw, radius;
        final boolean preview;
        final Object identity;
        final GroundCache ground;
        double x, y, z, age, packetX, packetY, packetZ, renderX, renderY, renderZ;
        double previousY, openSpace=1;
        boolean anchorReady;
        int duration;
        long exitClock = -1, lastPacket = clock;
        boolean seenCaster, low, simplified, terminal;
        boolean yellow, river;
        int portrait;
        StarryScene scene, standardScene, lowScene;
        StarryScene.Frame frame;
        Instance(UUID caster, long seed, double x, double y, double z, float yaw, float radius, int age, int duration,
                 boolean preview, boolean yellow, boolean river) {
            this.caster=caster; this.seed=seed; this.x=x; this.y=y; this.z=z; this.yaw=yaw; this.radius=radius;
            this.previousY=y;
            this.packetX=this.renderX=x; this.packetY=this.renderY=y; this.packetZ=this.renderZ=z;
            this.identity=preview?new Object():new CastIdentity(caster,seed);
            this.age=age; this.duration=duration; this.preview=preview; this.ground=new GroundCache(this);
            this.yellow=yellow; this.river=river;
        }
        void style(boolean yellow, boolean river) {
            if(this.yellow==yellow && this.river==river)return;
            this.yellow=yellow;this.river=river;
            scene=standardScene=lowScene=null;
        }
        double distance(Minecraft mc) { return distanceSquared(mc, x, y, z); }
        void tickAnchor(Player entity) {
            previousY=y;
            double nextX=entity!=null?entity.m_20185_():packetX;
            double nextY=entity!=null?entity.m_20186_():packetY;
            double nextZ=entity!=null?entity.m_20189_():packetZ;
            boolean movedFar=square(nextX-x)+square(nextZ-z)>64 || Math.abs(nextY-y)>8;
            x=nextX;z=nextZ;
            if(!anchorReady || movedFar){
                BlockHitResult floor=level.m_45547_(new ClipContext(new Vec3(x,nextY+.10,z),new Vec3(x,nextY-12,z),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,entity));
                y=floor.m_6662_()==HitResult.Type.MISS?nextY:floor.m_82450_().f_82480_;
                previousY=y;anchorReady=true;
                ground.invalidate();
            } else if(entity!=null && entity.m_20096_()) y=nextY;
            // A jump changes the camera, not the canvas or its terrain selection plane.
            BlockHitResult roof=level.m_45547_(new ClipContext(new Vec3(x,y+1.70,z),new Vec3(x,y+14,z),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,entity));
            double target=roof.m_6662_()==HitResult.Type.MISS?1:0;
            openSpace += Math.max(-.125,Math.min(.125,target-openSpace));
        }
        void renderAnchor(float p) {
            Player entity=level.m_46003_(caster);
            renderY=previousY+(y-previousY)*p;
            if(entity==null) { renderX=x; renderZ=z; return; }
            renderX=entity.f_19854_+(entity.m_20185_()-entity.f_19854_)*p;
            renderZ=entity.f_19856_+(entity.m_20189_()-entity.f_19856_)*p;
        }
        void stop() { stop(true); }
        void stop(boolean terminal) { this.terminal |= terminal; if (exitClock < 0) exitClock=clock; }
        double exitProgress(float p) { return exitClock < 0 ? 0 : Math.min(1, (clock + p - exitClock) / StarryScene.EXIT_TICKS); }
    }

    /** World-aligned collision-top cache. Never blends surfaces across a block boundary. */
    private static final class GroundCache implements StarryScene.Ground {
        final Instance owner;
        final int side;
        final long[] keys, sampled;
        final double[][][] faces;
        final int[] offsets;
        int cursor;
        GroundCache(Instance owner) {
            this.owner=owner;
            int radius=(int)Math.ceil(owner.radius*2.15)+2;
            side=radius*2+1;
            keys=new long[side*side]; Arrays.fill(keys,Long.MIN_VALUE);
            sampled=new long[keys.length];faces=new double[keys.length][][];
            Integer[] order=new Integer[keys.length];
            for(int n=0;n<order.length;n++) order[n]=n;
            Arrays.sort(order,Comparator.comparingInt(n -> { int dx=n%side-radius,dz=n/side-radius; return dx*dx+dz*dz; }));
            offsets=new int[order.length*2];
            for(int n=0;n<order.length;n++) { offsets[n*2]=order[n]%side-radius; offsets[n*2+1]=order[n]/side-radius; }
        }
        void invalidate(){Arrays.fill(keys,Long.MIN_VALUE);cursor=0;}
        int sample(ClientLevel world, Instance i, int budget) {
            int baseX=(int)Math.floor(i.x),baseZ=(int)Math.floor(i.z),used=0;
            for(int attempt=0;attempt<budget*3 && used<budget;attempt++) {
                int n=attempt<4?attempt:cursor++%(offsets.length/2);
                int x=baseX+offsets[n*2],z=baseZ+offsets[n*2+1],slot=slot(x,z);
                long key=key(x,z);
                if(keys[slot]==key && clock-sampled[slot]<40)continue;
                BlockPos column=new BlockPos(x,(int)Math.floor(i.y),z);
                if(!world.m_46805_(column)){keys[slot]=Long.MIN_VALUE;continue;}
                java.util.ArrayList<AABB> boxes=new java.util.ArrayList<>();
                double limit=i.y+1.35;
                for(int y=(int)Math.floor(limit);y>=(int)Math.floor(i.y-12);y--){
                    BlockPos pos=new BlockPos(x,y,z);
                    var shape=world.m_8055_(pos).m_60812_(world,pos);
                    boolean covered=false;
                    for(AABB box:shape.m_83299_()){
                        boxes.add(new AABB(x+box.f_82288_,y+box.f_82289_,z+box.f_82290_,x+box.f_82291_,y+box.f_82292_,z+box.f_82293_));
                        if(box.f_82288_<=0 && box.f_82290_<=0 && box.f_82291_>=1 && box.f_82293_>=1)covered=true;
                    }
                    if(covered)break;
                }
                java.util.ArrayList<double[]> exposed=new java.util.ArrayList<>();
                for(AABB box:boxes){
                    double top=box.f_82292_;
                    if(top>limit || top<i.y-12)continue;
                    java.util.ArrayList<double[]> pieces=new java.util.ArrayList<>();
                    pieces.add(new double[]{Math.max(x,box.f_82288_),Math.max(z,box.f_82290_),Math.min(x+1,box.f_82291_),Math.min(z+1,box.f_82293_),top});
                    for(AABB cover:boxes)if(cover.f_82292_>top+.001 && cover.f_82289_<top+.04){
                        java.util.ArrayList<double[]> next=new java.util.ArrayList<>();
                        for(double[] f:pieces){
                            double loX=Math.max(f[0],cover.f_82288_),loZ=Math.max(f[1],cover.f_82290_),hiX=Math.min(f[2],cover.f_82291_),hiZ=Math.min(f[3],cover.f_82293_);
                            if(loX>=hiX || loZ>=hiZ){next.add(f);continue;}
                            addFace(next,f[0],f[1],loX,f[3],top);addFace(next,hiX,f[1],f[2],f[3],top);
                            addFace(next,loX,f[1],hiX,loZ,top);addFace(next,loX,hiZ,hiX,f[3],top);
                        }
                        pieces=next;
                    }
                    exposed.addAll(pieces);
                }
                if(boxes.isEmpty()){
                    BlockHitResult hit=world.m_45547_(new ClipContext(new Vec3(x+.5,limit,z+.5),new Vec3(x+.5,i.y-12,z+.5),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,Minecraft.m_91087_().f_91074_));
                    if(hit.m_6662_()!=HitResult.Type.MISS)addFace(exposed,x,z,x+1,z+1,hit.m_82450_().f_82480_);
                }
                keys[slot]=key;sampled[slot]=clock;faces[slot]=exposed.toArray(new double[0][]);used++;
            }
            return used;
        }
        private static void addFace(java.util.List<double[]> out,double x0,double z0,double x1,double z1,double y){
            if(x1-x0>1e-7 && z1-z0>1e-7)out.add(new double[]{x0,z0,x1,z1,y});
        }
        public double sceneryVisibility(){return 1;}
        public boolean hasSurfaces(){return true;}
        public void surfaces(double x0,double z0,double x1,double z1,GroundProjection.SurfaceConsumer consumer){
            double ox=owner.renderX,oz=owner.renderZ;
            for(int z=(int)Math.floor(z0+oz);z<=Math.floor(z1+oz-1e-7);z++)
                for(int x=(int)Math.floor(x0+ox);x<=Math.floor(x1+ox-1e-7);x++){
                    double[][] list=read(x,z);if(list==null)continue;
                    for(double[] f:list)consumer.surface(f[0]-ox,f[1]-oz,f[2]-ox,f[3]-oz,f[4]-owner.renderY);
                }
        }
        public double height(double x,double z){
            double wx=owner.renderX+x,wz=owner.renderZ+z;
            double[][] list=read((int)Math.floor(wx),(int)Math.floor(wz));if(list==null)return Double.NaN;
            double top=Double.NEGATIVE_INFINITY;
            for(double[] f:list)if(wx>=f[0] && wx<=f[2] && wz>=f[1] && wz<=f[3])top=Math.max(top,f[4]);
            return Double.isFinite(top)?top-owner.renderY:Double.NaN;
        }
        double[][] read(int x,int z){int p=slot(x,z);return keys[p]==key(x,z)?faces[p]:null;}
        int slot(int x,int z){return Math.floorMod(x,side)+Math.floorMod(z,side)*side;}
        static long key(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    }

    /** Restore the actual incoming state, including custom renderers' blend/depth choices. */
    private static final class SavedState {
        final boolean blend=GL11.glIsEnabled(GL11.GL_BLEND),depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),cull=GL11.glIsEnabled(GL11.GL_CULL_FACE);
        final boolean mask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        final int depthFunc=GL11.glGetInteger(GL11.GL_DEPTH_FUNC),src=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),dst=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        final int srcA=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),dstA=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),equation=GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB),equationA=GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        final int active=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE),program=GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        final int vao=GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING),arrayBuffer=GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        final ShaderInstance shader=RenderSystem.getShader();
        final int texture=RenderSystem.getShaderTexture(0),boundTexture;
        final float[] color=RenderSystem.getShaderColor().clone();
        SavedState() { RenderSystem.activeTexture(GL13.GL_TEXTURE0); boundTexture=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D); RenderSystem.activeTexture(active); }
        void restore() {
            // Also reset ShaderInstance's private last-program cache on an exceptional draw path.
            ShaderInstance current = RenderSystem.getShader();
            if (current != null) current.m_173362_();
            RenderSystem.depthMask(mask); RenderSystem.depthFunc(depthFunc);
            if(depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if(cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            RenderSystem.blendFuncSeparate(src,dst,srcA,dstA); RenderSystem.blendEquation(equation);
            if (equationA != equation) GL20.glBlendEquationSeparate(equation,equationA);
            if(blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            RenderSystem.setShader(() -> shader); RenderSystem.setShaderTexture(0,texture);
            RenderSystem.setShaderColor(color[0],color[1],color[2],color[3]);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0); RenderSystem.bindTexture(boundTexture); RenderSystem.activeTexture(active);
            BufferUploader.m_231208_();
            GlStateManager._glBindVertexArray(vao); GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER,arrayBuffer);
            GlStateManager._glUseProgram(program);
        }
    }
}
