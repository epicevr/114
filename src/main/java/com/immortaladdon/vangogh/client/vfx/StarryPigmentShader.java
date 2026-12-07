package com.immortaladdon.vangogh.client.vfx;

import com.immortaladdon.vangogh.vfx.StarryScene;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.logging.LogUtils;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;

import java.io.IOException;

/** Scene-anchored pigment, using the existing POSITION_TEX_COLOR brush atlas. */
@Mod.EventBusSubscriber(modid = "vangogh", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StarryPigmentShader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Matrix4f INVERSE_VIEW = new Matrix4f();
    private static PigmentProgram program;

    private StarryPigmentShader() { }

    /** Used to preserve brush silhouettes when a resource pack makes registration fail. */
    public static boolean available() { return program != null; }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        // GameRenderer owns and closes registered programs on reload. Never retain its old handle.
        program = null;
        StarryPaintTexture.invalidate();
        PigmentProgram candidate = null;
        try {
            candidate = new PigmentProgram(event.getResourceProvider());
            event.registerShader(candidate, shader -> program = (PigmentProgram) shader);
        } catch (IOException | RuntimeException error) {
            if (candidate != null) candidate.close();
            LOGGER.warn("[StarryVFX] Pigment shader unavailable; using the vanilla brush-atlas shader", error);
        }
    }

    /** The renderer already applies this view to CPU vertices; remove it only for pigment sampling. */
    public static void prepareView(Matrix4f view) {
        INVERSE_VIEW.set(view).invert();
    }

    /** Origin is caster minus camera, subtracted in double precision by the caller. */
    public static void bind(double dx, double dy, double dz, int pass) {
        PigmentProgram current = program;
        if (current == null) {
            RenderSystem.setShader(GameRenderer::m_172820_);
            return;
        }
        current.materialPass = pass;
        current.inverseView.m_5679_(INVERSE_VIEW);
        current.sceneOrigin.m_5889_((float) dx, (float) dy, (float) dz);
        current.passUniform.m_5985_((float) pass);
        RenderSystem.setShader(() -> current);
    }

    private static final class PigmentProgram extends ShaderInstance {
        final Uniform inverseView, sceneOrigin, passUniform;
        int materialPass;

        PigmentProgram(ResourceProvider provider) throws IOException {
            // Forge's retained String constructor delegates to ResourceLocation. This also compiles
            // against the local unpatched SRG compile JAR, which lacks the newer overload.
            super(provider, "vangogh:starry_pigment", DefaultVertexFormat.f_85819_);
            inverseView = required("SceneInverseView");
            sceneOrigin = required("SceneOrigin");
            passUniform = required("MaterialPass");
        }

        private Uniform required(String name) throws IOException {
            Uniform uniform = m_173348_(name);
            if (uniform == null) {
                close();
                throw new IOException("Missing pigment shader uniform: " + name);
            }
            return uniform;
        }

        @Override
        public void m_173363_() {
            super.m_173363_();
            // ShaderInstance applies JSON blend state during BufferUploader.draw. Reapply the actual
            // pass here so its cached BlendMode cannot silently turn the additive pass into alpha.
            RenderSystem.enableBlend();
            if (materialPass == StarryScene.ADDITIVE) {
                RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE,
                        GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            } else {
                RenderSystem.defaultBlendFunc();
            }
        }
    }
}
