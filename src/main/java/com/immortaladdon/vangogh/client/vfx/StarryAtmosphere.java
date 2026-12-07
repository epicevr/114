package com.immortaladdon.vangogh.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.sound.SoundEngineLoadEvent;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Viewer-local atmosphere. Never writes options, weather, world time or vanilla sky state. */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = "vangogh", value = Dist.CLIENT)
public final class StarryAtmosphere {
    private static final int[] CUES = {0, 24, 56, 90, 120, 150};
    private static final String[] NAMES = {"brush", "inhale", "crack", "village", "galaxy", "settle"};
    private static final float[] GAINS = {.66f, .68f, .75f, .48f, .64f, .50f};
    private static final List<SceneSound> SOUNDS = new ArrayList<>();
    private static final Map<Object, CueState> CUE_STATES = new LinkedHashMap<>();
    private static volatile float strength;
    private static volatile float duckStrength;
    private static float audioStrength;
    private static Object activeIdentity;
    private static float lastRefresh;
    private static SceneSound idle;
    private static BufferBuilder vignetteBuffer = new BufferBuilder(32768);
    private StarryAtmosphere() {}

    /** Called once at client END tick by the renderer, including its twenty-tick fade-out. */
    public static void tick(double ageTicks, float enclosureStrength) {
        Minecraft mc = Minecraft.m_91087_();
        if (mc.f_91073_ == null || mc.f_91074_ == null) { clear(); return; }
        Object identity = StarryRenderer.viewerIdentity();
        if (ageTicks < 0 || identity == null) { deactivate(); return; }
        if (mc.m_91104_()) return; // integrated-server pause freezes audio and timeline together
        boolean changed = !Objects.equals(activeIdentity, identity);
        if (changed) stopSounds();
        CueState state = CUE_STATES.get(identity);
        boolean first = state == null;
        if (first) {
            if (CUE_STATES.size() >= 64) CUE_STATES.remove(CUE_STATES.keySet().iterator().next());
            state = new CueState();
            CUE_STATES.put(identity, state);
        }
        activeIdentity = identity;
        audioStrength = clamp(StarryRenderer.viewerStrength());
        float entry = smooth((float)(ageTicks / 24.0));
        strength = audioStrength * entry * .72f;
        duckStrength = audioStrength * entry * mix(1, .55f, daylight());
        // Late join/correction only plays a cue at its own boundary; never catches up a backlog.
        // Ledger keys include caster+cast seed. Returning to an already-seen dominant consumes
        // its skipped boundaries instead of replaying them, even after culling/reinstantiation.
        int cueMask = consumeCues(state, ageTicks, !changed || first);
        for (int i = 0; i < CUES.length; i++)
            if ((cueMask & (1 << i)) != 0) play(NAMES[i], GAINS[i], false);
        if (ageTicks >= 160 && (idle == null || idle.stopped))
            idle = play("idle", .38f, true);
        if (!changed && !state.exitPlayed && ageTicks > 8 && audioStrength < state.lastStrength - .015f) {
            state.exitPlayed = true;
            play("exit", .42f, false);
        }
        SOUNDS.removeIf(s -> s.stopped);
        if (Math.abs(duckStrength - lastRefresh) > .008f || (duckStrength == 0 && lastRefresh != 0)) {
            refreshVolumes();
            lastRefresh = duckStrength;
        }
        state.highAge = Math.max(state.highAge, ageTicks);
        state.lastStrength = audioStrength;
    }

    public static void clear() {
        deactivate();
        CUE_STATES.clear();
    }

    private static void deactivate() {
        boolean restore = strength != 0 || lastRefresh != 0;
        strength = duckStrength = audioStrength = 0;
        stopSounds();
        activeIdentity = null;
        lastRefresh = 0;
        if (restore) refreshVolumes();
    }

    private static final class CueState {
        int mask;
        double highAge = -1;
        float lastStrength;
        boolean exitPlayed;
    }

    private static int consumeCues(CueState state, double age, boolean allowBoundary) {
        int play = 0;
        for (int i = 0; i < CUES.length; i++) {
            if (age < CUES[i] || (state.mask & (1 << i)) != 0) continue;
            if (allowBoundary && state.highAge < CUES[i] && age - CUES[i] <= 2.5)
                play |= 1 << i;
            state.mask |= 1 << i;
        }
        state.highAge = Math.max(state.highAge, age);
        return play;
    }

    /** Used by the client-only SoundEngine mixin at both new-play and channel-refresh paths. */
    public static float volumeMultiplier(SoundSource category) {
        if (category == SoundSource.MUSIC || category == SoundSource.AMBIENT)
            return 1 - .82f * duckStrength;
        if (category == SoundSource.WEATHER) return 1 - .68f * duckStrength;
        return 1;
    }

    private static void refreshVolumes() {
        Minecraft mc = Minecraft.m_91087_();
        // Engine refreshes all active channels, including already-running music. This merely
        // reapplies the current saved value; it never calls Options#setSoundSourceVolume/save.
        mc.m_91106_().m_120358_(SoundSource.AMBIENT, mc.f_91066_.m_92147_(SoundSource.AMBIENT));
    }

    private static SceneSound play(String name, float gain, boolean loop) {
        SceneSound sound = new SceneSound(name, gain, loop);
        SOUNDS.add(sound);
        Minecraft.m_91087_().m_91106_().m_120367_(sound);
        return sound;
    }

    private static void stopSounds() {
        Minecraft mc = Minecraft.m_91087_();
        for (SceneSound sound : SOUNDS) {
            sound.stopped = true;
            mc.m_91106_().m_120399_(sound);
        }
        SOUNDS.clear();
        idle = null;
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    @SubscribeEvent public static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (strength <= 0 || event.getCamera().m_167685_() != FogType.NONE) return;
        float daylight = daylight(), a = strength * mix(.50f, .22f, daylight);
        event.setRed(mix(event.getRed(), mix(.043f, .157f, daylight), a));
        event.setGreen(mix(event.getGreen(), mix(.106f, .545f, daylight), a));
        event.setBlue(mix(event.getBlue(), mix(.227f, .659f, daylight), a));
    }

    @SubscribeEvent public static void fogDistance(ViewportEvent.RenderFog event) {
        if (strength <= 0 || event.getType() != FogType.NONE) return;
        // The sunflower state preserves the open daytime distance. Its blue after-paint may
        // cool the distant horizon during exit, while viewerStrength fades it back to the world.
        float night = 1 - daylight();
        if (night <= .001f) return;
        float far = event.getFarPlaneDistance();
        float target = Math.min(far, 52f);
        event.setFarPlaneDistance(mix(far, target, strength * night * .50f));
        event.setNearPlaneDistance(mix(event.getNearPlaneDistance(),
                Math.min(event.getNearPlaneDistance(), 12f), strength * night * .50f));
        event.setCanceled(true);
    }

    /** One event and one draw call, no texture dependency and no coverage in the inner ellipse. */
    @SubscribeEvent public static void vignette(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.m_91087_();
        float daylight = daylight();
        float edge = clamp(StarryRenderer.vignette()) * mix(1, .30f, daylight);
        if (edge < .001f || mc.f_91073_ == null || mc.f_91080_ != null || mc.f_91066_.f_92062_) return;
        GuiGraphics gui = event.getGuiGraphics();
        GuiSavedState state = new GuiSavedState();
        boolean completed = false;
        try {
            gui.m_280262_();
            float w = gui.m_280182_(), h = gui.m_280206_();
            Matrix4f matrix = gui.m_280168_().m_85850_().m_252922_();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.setShader(GameRenderer::m_172811_);
            BufferBuilder b = vignetteBuffer;
            b.m_166779_(VertexFormat.Mode.QUADS, DefaultVertexFormat.f_85815_);
            for (int ring = 0; ring < 10; ring++) {
                float r0 = .70f + ring * .10f, r1 = r0 + .10f;
                int a0 = Math.round(150 * edge * smooth((r0 - .70f) / .85f));
                int a1 = Math.round(150 * edge * smooth((r1 - .70f) / .85f));
                for (int segment = 0; segment < 64; segment++) {
                    double t0 = segment * Math.PI / 32, t1 = (segment + 1) * Math.PI / 32;
                    vertex(b, matrix, w, h, r0, t0, a0);
                    vertex(b, matrix, w, h, r1, t0, a1);
                    vertex(b, matrix, w, h, r1, t1, a1);
                    vertex(b, matrix, w, h, r0, t1, a0);
                }
            }
            BufferUploader.m_231202_(b.m_231175_());
            completed = true;
        } finally {
            try {
                // Own the builder: an incomplete vertex or failed GPU upload can be abandoned
                // without corrupting the shared Tesselator or double-releasing an uploaded batch.
                if (!completed) vignetteBuffer = new BufferBuilder(32768);
            } finally {
                state.restore();
            }
        }
    }

    /** Matches the world renderer's actual incoming state restoration, including GL caches. */
    private static final class GuiSavedState {
        final boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
                cull = GL11.glIsEnabled(GL11.GL_CULL_FACE), mask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        final int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC), src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),
                dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), srcA = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),
                dstA = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA), equation = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB),
                equationA = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        final int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE), program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM),
                vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING), arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        final ShaderInstance shader = RenderSystem.getShader();
        final int texture = RenderSystem.getShaderTexture(0), boundTexture;
        final float[] color = RenderSystem.getShaderColor().clone();
        GuiSavedState() {
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            RenderSystem.activeTexture(active);
        }
        void restore() {
            ShaderInstance current = RenderSystem.getShader();
            if (current != null) current.m_173362_(); // Reset ShaderInstance's last-program cache.
            RenderSystem.depthMask(mask);
            RenderSystem.depthFunc(depthFunc);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            RenderSystem.blendFuncSeparate(src, dst, srcA, dstA);
            RenderSystem.blendEquation(equation);
            if (equationA != equation) GL20.glBlendEquationSeparate(equation, equationA);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            RenderSystem.bindTexture(boundTexture);
            RenderSystem.activeTexture(active);
            BufferUploader.m_231208_(); // Invalidate the uploader's last-buffer binding cache.
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer);
            GlStateManager._glUseProgram(program);
        }
    }

    private static void vertex(BufferBuilder b, Matrix4f m, float w, float h, float r, double t, int alpha) {
        float day = daylight();
        b.m_252986_(m, w * .5f * (1 + r * (float)Math.cos(t)),
                h * .5f * (1 + r * (float)Math.sin(t)), 0)
                .m_6122_(Math.round(mix(11, 40, day)), Math.round(mix(27, 139, day)),
                        Math.round(mix(58, 168, day)), alpha).m_5752_();
    }
    private static float daylight() { return StarryRenderer.viewerYellow() ? 1 - StarryRenderer.viewerCooling() : 0; }
    private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
    private static float smooth(float v) { v = clamp(v); return v * v * (3 - 2 * v); }
    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    /** Tickable gives the looping bed and cue tails a live viewer-strength envelope. */
    private static final class SceneSound extends AbstractSoundInstance implements TickableSoundInstance {
        final float gain;
        boolean stopped;
        int ticks;
        final int maxTicks;
        SceneSound(String name, float gain, boolean loop) {
            super(new ResourceLocation("vangogh", "starry." + name), SoundSource.RECORDS,
                    SoundInstance.m_235150_());
            this.gain = gain;
            this.maxTicks = loop ? Integer.MAX_VALUE : 80;
            f_119573_ = gain * audioStrength;
            f_119574_ = 1;
            f_119578_ = loop;
            f_119579_ = 0;
            f_119580_ = SoundInstance.Attenuation.NONE;
            f_119582_ = true;
        }
        @Override public void m_7788_() {
            f_119573_ = gain * audioStrength;
            if (++ticks >= maxTicks || audioStrength <= .001f) stopped = true;
        }
        @Override public boolean m_7801_() { return stopped; }
        @Override public boolean m_7784_() { return true; }
    }

    @OnlyIn(Dist.CLIENT)
    @Mod.EventBusSubscriber(modid = "vangogh", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Reload {
        private Reload() {}
        @SubscribeEvent public static void soundReload(SoundEngineLoadEvent event) {
            // The engine has disposed its old channels. Preserve the timeline, so a resource
            // reload can resume the idle bed but can never replay historical entry cues.
            Minecraft.m_91087_().execute(() -> { stopSounds(); lastRefresh = -1; });
        }
    }
}
