package com.immortaladdon.vangogh.client.vfx;

import com.immortaladdon.vangogh.vfx.PaintCombatScene;
import com.immortaladdon.vangogh.vfx.StarryScene;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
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

/** Bounded entity-attached paint and directional, alpha-only knife strokes. No post/bloom pass. */
@Mod.EventBusSubscriber(modid = "vangogh", value = Dist.CLIENT)
public final class PaintCombatRenderer {
    private static final int MAX_MARKS = 96, MAX_EFFECTS = 24, MAX_FRAME_VERTICES = 90000;
    private static final ResourceLocation ATLAS = new ResourceLocation("vangogh", "textures/vfx/oil_atlas.png");
    private static final ResourceLocation KNIFE_MASK=new ResourceLocation("vangogh","textures/vfx/knife_mask.png");
    private static final LinkedHashMap<UUID, Instance> MARKS = new LinkedHashMap<>();
    private static final LinkedHashMap<EffectKey, Instance> EFFECTS = new LinkedHashMap<>();
    private static final ArrayList<Instance> VISIBLE = new ArrayList<>(MAX_MARKS + MAX_EFFECTS);
    private static final PaintCombatScene SCENE = new PaintCombatScene();
    private static final BufferBuilder BUFFER = new BufferBuilder(524288);
    private static final StarryAlphaOrder ORDER = new StarryAlphaOrder();
    private static ClientLevel level;
    private static long clock;
    private static int portraitFlashUntil;
    private static int groundPatchesLeft;
    public static int lastVertices, lastMarks, lastEffects;
    private PaintCombatRenderer() { }

    /** Plain fields keep the standalone visual lab independent of all common-side gameplay classes. */
    public static void receive(int kind, UUID target, int entityId, UUID owner, boolean yellow,
            int layers, int cap, double x, double y, double z, double ownerX, double ownerY, double ownerZ,
            float radius, int life, long seed, int age) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ == null || mc.f_91074_ == null) { clear(); return; }
        if (level != mc.f_91073_) { clear(); level = mc.f_91073_; }
        if (kind < 0 || kind > 3 || target == null || owner == null || layers < 0 || cap < 1 || life < 1 || age < 0 || age >= life
                || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Double.isFinite(ownerX) || !Double.isFinite(ownerY) || !Double.isFinite(ownerZ)) return;
        if (kind == PaintCombatScene.MARK && layers == 0) { MARKS.remove(target); return; }
        if (mc.f_91074_.m_20275_(x, y, z) > 80 * 80) return;
        Instance i = new Instance();
        i.kind = kind; i.target = target; i.owner = owner; i.entityId = entityId; i.yellow = yellow;
        i.layers = Math.min(14, layers); i.cap = Math.min(14, cap); i.x = x; i.y = y; i.z = z;
        i.ownerX = ownerX; i.ownerY = ownerY; i.ownerZ = ownerZ;
        i.radius = Math.max(1, Math.min(6, Float.isFinite(radius) ? radius : 4));
        i.life = Math.min(200, life); i.seed = seed; i.start = clock - age;
        Entity entity = level.m_6815_(entityId);
        if (entity != null && entity.m_20148_().equals(target)) { i.width = entity.m_20205_(); i.height = entity.m_20206_(); }
        if (kind == PaintCombatScene.MARK) {
            MARKS.put(target, i);
            while (MARKS.size() > MAX_MARKS) MARKS.remove(MARKS.keySet().iterator().next());
        } else {
            EFFECTS.put(new EffectKey(target, kind, seed), i);
            while (EFFECTS.size() > MAX_EFFECTS) EFFECTS.remove(EFFECTS.keySet().iterator().next());
            if (kind == PaintCombatScene.PORTRAIT && mc.f_91074_.m_20148_().equals(target) && age < 10)
                portraitFlashUntil = (int) (clock + 10 - age);
        }
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ == null || mc.f_91074_ == null || mc.f_91073_ != level) { clear(); level = mc.f_91073_; return; }
        if (mc.m_91104_()) return;
        clock++;
        groundPatchesLeft=2; // At most 50 short terrain rays per tick across all combat effects.
        trim(MARKS.values().iterator(), mc); trim(EFFECTS.values().iterator(), mc);
    }
    private static void trim(Iterator<Instance> it, Minecraft mc) {
        while (it.hasNext()) {
            Instance i = it.next();
            if (clock - i.start >= i.life || mc.f_91074_.m_20275_(i.x, i.y, i.z) > 80 * 80) { it.remove(); continue; }
            if (i.kind == PaintCombatScene.MARK || i.kind == PaintCombatScene.PORTRAIT || i.kind == PaintCombatScene.CAFE) {
                Entity target = level.m_6815_(i.entityId);
                if (target == null || !target.m_20148_().equals(i.target) || !target.m_6084_()) { it.remove(); continue; }
                i.x = target.m_20185_(); i.y = target.m_20186_(); i.z = target.m_20189_();
                i.width = target.m_20205_(); i.height = target.m_20206_();
            }
            if((i.kind==PaintCombatScene.DETONATE && !i.yellow || i.kind==PaintCombatScene.CAFE) && groundPatchesLeft>0 &&
                (i.ground==null || i.kind==PaintCombatScene.CAFE && i.ground.needsRefresh(i.x,i.y,i.z))) {
                i.ground=new GroundPatch(i.x,i.y,i.z,mc);groundPatchesLeft--;
            }
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        lastVertices=lastMarks=lastEffects=0;
        if (MARKS.isEmpty() && EFFECTS.isEmpty()) return;
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ != level || mc.f_91074_ == null) { clear(); return; }
        float partial = mc.m_91104_() ? 0 : event.getPartialTick();
        Vec3 camera = event.getCamera().m_90583_();
        VISIBLE.clear(); VISIBLE.addAll(MARKS.values()); VISIBLE.addAll(EFFECTS.values());
        VISIBLE.removeIf(i -> distance(i, camera) > 64 * 64);
        VISIBLE.sort(Comparator.comparingDouble((Instance i) -> distance(i, camera)));
        int estimated = 0;
        for (Iterator<Instance> it = VISIBLE.iterator(); it.hasNext();) {
            Instance i = it.next();
            int cost = i.kind == PaintCombatScene.MARK ? Math.min(12, i.layers) * 36 * (i.layers >= i.cap ? 2 : 1)
                    : i.kind == PaintCombatScene.DETONATE ? 3000 : 600;
            if (estimated + cost > MAX_FRAME_VERTICES) it.remove(); else estimated += cost;
        }
        java.util.Collections.reverse(VISIBLE);
        Matrix4f view = event.getPoseStack().m_85850_().m_252922_();
        SavedState state = new SavedState(); lastVertices = lastMarks = lastEffects = 0;
        try {
            RenderSystem.enableDepthTest(); RenderSystem.depthFunc(GL11.GL_LEQUAL); RenderSystem.depthMask(false);
            RenderSystem.disableCull(); RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
            RenderSystem.setShaderTexture(0, ATLAS); RenderSystem.setShaderColor(1, 1, 1, 1);
            StarryPaintTexture.prepare(ATLAS);
            StarryPigmentShader.prepareView(view);
            for (Instance i : VISIBLE) {
                double x = i.x, y = i.y, z = i.z;
                if (i.kind != PaintCombatScene.DETONATE) {
                    Entity target = level.m_6815_(i.entityId);
                    if (target == null || !target.m_20148_().equals(i.target)) continue;
                    x = target.f_19854_ + (target.m_20185_() - target.f_19854_) * partial;
                    y = target.f_19855_ + (target.m_20186_() - target.f_19855_) * partial;
                    z = target.f_19856_ + (target.m_20189_() - target.f_19856_) * partial;
                }
                double yaw = i.kind == PaintCombatScene.DETONATE ? Math.atan2(camera.f_82479_ - x, camera.f_82481_ - z) : 0;
                double cy = Math.cos(yaw), sy = Math.sin(yaw);
                Entity owner = level.m_46003_(i.owner);
                double ox = owner == null ? i.ownerX : owner.m_20185_(), oy = owner == null ? i.ownerY : owner.m_20186_(), oz = owner == null ? i.ownerZ : owner.m_20189_();
                double age = i.kind == PaintCombatScene.MARK ? (clock + partial) % 10000 : clock - i.start + partial;
                // Detonation faces the observer; convert each local ground sample back to world X/Z.
                final double cos = cy, sin = sy, surfaceX=x, surfaceY=y, surfaceZ=z;
                SCENE.setGround(i.ground == null ? null : (gx, gz) -> i.ground.height(
                        gx*cos+gz*sin+surfaceX-i.ground.originX,-gx*sin+gz*cos+surfaceZ-i.ground.originZ)
                        +i.ground.originY-surfaceY);
                SCENE.update(i.kind, i.seed, i.yellow, i.layers, i.cap, i.width, i.height, i.radius,
                        age, i.kind == PaintCombatScene.MARK ? 10035 : i.life,
                        (ox - x) * cy - (oz - z) * sy, oy - y, (ox - x) * sy + (oz - z) * cy);
                if(i.kind==PaintCombatScene.MARK) {
                    float expiry=(float)Math.max(0,Math.min(1,(i.life-(clock-i.start+partial))/7.0));
                    for(int n=0;n<SCENE.vertexCount;n++)SCENE.vertices[n*PaintCombatScene.STRIDE+8]*=expiry;
                }
                if (lastVertices + SCENE.vertexCount > MAX_FRAME_VERTICES) continue;
                draw(view, x - camera.f_82479_, y - camera.f_82480_, z - camera.f_82481_, cy, sy);
                if (i.kind == PaintCombatScene.MARK) lastMarks++; else lastEffects++;
            }
        } finally {
            if (BUFFER.m_85732_()) BUFFER.m_231175_().m_231200_();
            state.restore();
        }
    }
    private static void draw(Matrix4f view, double dx, double dy, double dz, double cy, double sy) {
        if (SCENE.vertexCount < 3) return;
        StarryPigmentShader.bind(dx, dy, dz, StarryScene.ALPHA);
        BUFFER.m_166779_(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.f_85819_);
        float[] v = SCENE.vertices;
        // Transform the camera-depth direction into the brush's local basis for alpha ordering.
        int[] order = ORDER.sort(v, SCENE.vertexCount, PaintCombatScene.STRIDE,
                (float) (view.m02() * cy - view.m22() * sy), view.m12(), (float) (view.m02() * sy + view.m22() * cy));
        for (int n = 0; n < SCENE.vertexCount; n++) {
            int p = (order[n / 3] + n % 3) * PaintCombatScene.STRIDE;
            float u = v[p + 3];
            float vv = v[p + 4];
            BUFFER.m_252986_(view, (float) (dx + v[p] * cy + v[p + 2] * sy), (float) (dy + v[p + 1]),
                    (float) (dz - v[p] * sy + v[p + 2] * cy)).m_7421_(u, vv)
                    .m_85950_(v[p + 5], v[p + 6], v[p + 7], v[p + 8]).m_5752_();
        }
        BufferUploader.m_231202_(BUFFER.m_231175_()); lastVertices += SCENE.vertexCount;
    }

    @SubscribeEvent public static void flash(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.m_91087_();
        int remaining = portraitFlashUntil - (int) clock;
        if (remaining <= 0 || mc.f_91074_ == null || mc.f_91066_.f_92062_) return;
        GuiGraphics g = event.getGuiGraphics(); int w = mc.m_91268_().m_85445_(), h = mc.m_91268_().m_85446_();
        float alpha=Math.min(.58f,remaining*.058f);
        g.m_280262_(); SavedState state=new SavedState();
        try {
            RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
            RenderSystem.disableDepthTest();RenderSystem.depthMask(false);RenderSystem.disableCull();
            RenderSystem.setShaderColor(1,1,1,1);RenderSystem.setShader(GameRenderer::m_172820_);RenderSystem.setShaderTexture(0,KNIFE_MASK);
            Matrix4f matrix=g.m_280168_().m_85850_().m_252922_();
            BUFFER.m_166779_(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.f_85819_);
            edgeStroke(matrix,-2,h*.19f,w*.045f,h*.40f,3.8f,0xF5EBD1,alpha);
            edgeStroke(matrix,1,h*.24f,w*.037f,h*.44f,2.2f,0x6E2833,alpha);
            edgeStroke(matrix,w+2,h*.64f,w*.955f,h*.43f,3.0f,0xF2C230,alpha);
            BufferUploader.m_231202_(BUFFER.m_231175_());
        } finally {
            if(BUFFER.m_85732_())BUFFER.m_231175_().m_231200_();state.restore();
        }
    }
    private static void edgeStroke(Matrix4f m,float x0,float y0,float x1,float y1,float width,int rgb,float alpha) {
        double dx=x1-x0,dy=y1-y0,len=Math.hypot(dx,dy),nx=-dy/len,ny=dx/len;
        for(int j=0;j<12;j++){
            double t0=j/12.0,t1=(j+1.0)/12,w0=width*2.7*(.55+.45*Math.sin(Math.PI*t0)),w1=width*2.7*(.55+.45*Math.sin(Math.PI*t1));
            double ax=x0+dx*t0,ay=y0+dy*t0,bx=x0+dx*t1,by=y0+dy*t1;
            guiVertex(m,ax+nx*w0,ay+ny*w0,t0,0,rgb,alpha);guiVertex(m,bx+nx*w1,by+ny*w1,t1,0,rgb,alpha);guiVertex(m,bx-nx*w1,by-ny*w1,t1,1,rgb,alpha);
            guiVertex(m,ax+nx*w0,ay+ny*w0,t0,0,rgb,alpha);guiVertex(m,bx-nx*w1,by-ny*w1,t1,1,rgb,alpha);guiVertex(m,ax-nx*w0,ay-ny*w0,t0,1,rgb,alpha);
        }
    }
    private static void guiVertex(Matrix4f m,double x,double y,double u,double v,int rgb,float a) {
        BUFFER.m_252986_(m,(float)x,(float)y,0).m_7421_((float)u,(float)v)
            .m_85950_((rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f,a).m_5752_();
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }
    public static void clear() { MARKS.clear(); EFFECTS.clear(); VISIBLE.clear(); level = null; clock = 0; portraitFlashUntil = 0; lastVertices = lastMarks = lastEffects = 0; }
    private static double distance(Instance i, Vec3 c) { double x = i.x - c.f_82479_, y = i.y - c.f_82480_, z = i.z - c.f_82481_; return x * x + y * y + z * z; }
    private record EffectKey(UUID target, int kind, long seed) { }
    private static final class Instance {
        int kind, entityId, layers, cap, life; UUID target, owner; boolean yellow; long start, seed;
        double x, y, z, ownerX, ownerY, ownerZ, radius, width = .6, height = 1.8;
        GroundPatch ground;
    }
    private static final class GroundPatch {
        final double[] heights = new double[25];
        final double originX,originY,originZ;final long built=clock;
        GroundPatch(double x, double y, double z, Minecraft mc) {
            originX=x;originY=y;originZ=z;
            for (int iz = 0; iz < 5; iz++) for (int ix = 0; ix < 5; ix++) {
                double gx = x + (ix - 2) * .5, gz = z + (iz - 2) * .5;
                BlockHitResult hit = level.m_45547_(new ClipContext(new Vec3(gx, y + .5, gz),
                        new Vec3(gx, y - 5, gz), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.f_91074_));
                heights[iz * 5 + ix] = hit.m_6662_() == HitResult.Type.MISS ? Double.NaN : hit.m_82450_().f_82480_ - y;
            }
        }
        boolean needsRefresh(double x,double y,double z) {return clock-built>=20 || Math.abs(y-originY)>.25 || Math.hypot(x-originX,z-originZ)>.3;}
        double height(double x, double z) {
            if(Math.abs(x)>1 || Math.abs(z)>1)return Double.NaN;
            double gx = Math.max(0, Math.min(3.9999, (x + 1) * 2)), gz = Math.max(0, Math.min(3.9999, (z + 1) * 2));
            int ix = (int) gx, iz = (int) gz; double tx = gx - ix, tz = gz - iz;
            double a = heights[iz * 5 + ix], b = heights[iz * 5 + ix + 1], c = heights[(iz + 1) * 5 + ix], d = heights[(iz + 1) * 5 + ix + 1];
            if (!Double.isFinite(a + b + c + d) || Math.max(Math.max(a, b), Math.max(c, d)) - Math.min(Math.min(a, b), Math.min(c, d)) > .55) return Double.NaN;
            return (a + (b - a) * tx) * (1 - tz) + (c + (d - c) * tx) * tz;
        }
    }
    private static final class SavedState {
        final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        final boolean mask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        final int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC), src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        final int srcA = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstA = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA), equation = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB), equationA = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        final int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE), program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        final int vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING), array = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        final ShaderInstance shader = RenderSystem.getShader(); final int texture = RenderSystem.getShaderTexture(0), bound;
        final float[] color = RenderSystem.getShaderColor().clone();
        SavedState() { RenderSystem.activeTexture(GL13.GL_TEXTURE0); bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D); RenderSystem.activeTexture(active); }
        void restore() {
            ShaderInstance current = RenderSystem.getShader(); if (current != null) current.m_173362_();
            RenderSystem.depthMask(mask); RenderSystem.depthFunc(depthFunc);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            RenderSystem.blendFuncSeparate(src, dst, srcA, dstA); RenderSystem.blendEquation(equation);
            if (equation != equationA) GL20.glBlendEquationSeparate(equation, equationA);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            RenderSystem.setShader(() -> shader); RenderSystem.setShaderTexture(0, texture); RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0); RenderSystem.bindTexture(bound); RenderSystem.activeTexture(active);
            BufferUploader.m_231208_(); GlStateManager._glBindVertexArray(vao); GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, array); GlStateManager._glUseProgram(program);
        }
    }
}
