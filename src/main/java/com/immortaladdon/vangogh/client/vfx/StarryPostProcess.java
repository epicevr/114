package com.immortaladdon.vangogh.client.vfx;

import com.immortaladdon.vangogh.vfx.StarryLightRig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.*;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.lang.reflect.Method;

/** Owns one colour/depth capture, a half-size emitter and two quarter-size bloom targets. */
@Mod.EventBusSubscriber(modid = "vangogh", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StarryPostProcess {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_LIGHTS = 16;
    private static final float[] LIGHT_POSITION = new float[MAX_LIGHTS * 4], LIGHT_COLOR = new float[MAX_LIGHTS * 4];
    private static final float[] RIG = new float[StarryLightRig.LIGHTS * StarryLightRig.STRIDE];
    private static final float[] MATRIX = new float[16], ZERO = new float[4];
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Target CAPTURE = new Target(), EMITTER = new Target(), BLUR_A = new Target(), BLUR_B = new Target();
    private static int lightProgram, blurProgram, compositeProgram, fullscreenVao, lightCount;
    private static int mainFramebuffer, width, height, depthFormat;
    private static float bloomEnergy;
    private static boolean failed, captured;
    private static String status = "resources pending";
    private static String lastFailure = "";
    private static ShaderInstance emission;
    private static State emissionState;
    private static boolean irisResolved;
    private static boolean irisUncertain;
    private static Object irisApi;
    private static Method irisEnabled;
    public static long lightingPasses, bloomPasses, captures, reallocations;
    public static int depthAttachmentType, depthAttachmentId, depthRawFormat, depthBits, depthComponentType;
    public static int depthCopyFormat, depthCopyBits, depthCopyComponentType;
    public static double diagnosticLightDelta, diagnosticBloomDelta, diagnosticLightMax, diagnosticBloomMax;
    public static long diagnosticSamples;
    private static long frames;
    private static boolean diagnosticFrame;
    private static java.nio.ByteBuffer diagnosticBefore, diagnosticAfter;

    private StarryPostProcess() { }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        try (State ignored = new State()) {
            releaseTargets();
            deletePrograms();
            emission = null; failed = false; captured = false; lastFailure = "";
            String vertex = read(event.getResourceProvider(), "starry_post_fullscreen.vsh");
            lightProgram = link(vertex, read(event.getResourceProvider(), "starry_post_light.fsh"));
            blurProgram = link(vertex, read(event.getResourceProvider(), "starry_post_blur.fsh"));
            compositeProgram = link(vertex, read(event.getResourceProvider(), "starry_post_composite.fsh"));
            fullscreenVao = GL30.glGenVertexArrays();
            event.registerShader(new EmissionProgram(event.getResourceProvider()), shader -> emission = shader);
            status = "ready";
        } catch (IOException | RuntimeException error) {
            deletePrograms(); failed = true; status = "resource fallback"; lastFailure = error.toString();
            LOGGER.warn("[StarryVFX] Post resources unavailable; retaining direct scene rendering", error);
        }
    }

    public static String status() { return status; }
    public static String failureMessage() { return lastFailure; }
    public static String depthDescription() {
        return "type="+depthAttachmentType+", id="+depthAttachmentId+", rawFormat="+depthRawFormat
                +", bits="+depthBits+", componentType="+depthComponentType+", copyFormat="+depthCopyFormat
                +", copyBits="+depthCopyBits+", copyComponentType="+depthCopyComponentType;
    }
    public static boolean available() { return !failed && lightProgram != 0 && emission != null; }
    public static boolean active() { return captured && !failed; }
    public static int ownedWidth() { return CAPTURE.width; }
    public static int ownedHeight() { return CAPTURE.height; }
    public static void resetLights() { lightCount = 0; bloomEnergy = 0; captured = false; }

    public static void addRig(double age, double exit, double radius, float yaw, double dx, double dy, double dz) {
        StarryLightRig.sample(age, exit, radius, yaw, RIG);
        bloomEnergy = Math.max(bloomEnergy, (float)StarryLightRig.bloomEnvelope(age, exit));
        for (int light = 0; light < StarryLightRig.LIGHTS && lightCount < MAX_LIGHTS; light++) {
            int p = light * StarryLightRig.STRIDE;
            if (RIG[p + 7] <= .00001f) continue;
            int dest = lightCount++ * 4;
            LIGHT_POSITION[dest] = (float)(dx + RIG[p]);
            LIGHT_POSITION[dest+1] = (float)(dy + RIG[p+1]);
            LIGHT_POSITION[dest+2] = (float)(dz + RIG[p+2]);
            LIGHT_POSITION[dest+3] = RIG[p+3];
            System.arraycopy(RIG, p+4, LIGHT_COLOR, dest, 4);
        }
    }

    /** Called after solid/alpha geometry, before the directly rendered additive cores and all GUI. */
    public static boolean captureAndLight(Matrix4f cpuView, Matrix4f projection) {
        captured = false;
        if (failed || lightProgram == 0 || emission == null) return false;
        if ((!StarryRenderSettings.bloomEnabled || StarryRenderSettings.bloomStrength <= 0)
                && (!StarryRenderSettings.lightEnabled || StarryRenderSettings.lightStrength <= 0)) return false;
        if (shaderPackEnabled()) { status = "shader pack fallback"; return false; }
        try (State incoming = new State()) {
            mainFramebuffer = incoming.drawFramebuffer;
            // Unknown late-render targets may use a different depth convention or projection.
            if (mainFramebuffer != Minecraft.m_91087_().m_91385_().f_83920_
                    || incoming.viewport[0] != 0 || incoming.viewport[1] != 0
                    || GL11.glGetInteger(GL13.GL_SAMPLES) > 0) {
                status = "unknown target fallback"; return false;
            }
            int w = incoming.viewport[2], h = incoming.viewport[3];
            if (w < 2 || h < 2) return false;
            int format = currentDepthFormat();
            if (format == 0) { status = "depth attachment fallback"; return false; }
            ensureTargets(w, h, format);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mainFramebuffer);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, CAPTURE.framebuffer);
            // One combined full-size copy per frame. No UI, threshold extraction or attachment feedback.
            GL30.glBlitFramebuffer(0,0,w,h,0,0,w,h,GL11.GL_COLOR_BUFFER_BIT|GL11.GL_DEPTH_BUFFER_BIT,GL11.GL_NEAREST);
            captured = true; captures++;
            diagnosticFrame = Boolean.getBoolean("starry.native.enabled") && ++frames % 60 == 0;
            if (StarryRenderSettings.lightEnabled && StarryRenderSettings.lightStrength > 0 && lightCount > 0) {
                diagnosticRead(true);
                fullscreen(mainFramebuffer, w, h, lightProgram);
                texture(0, CAPTURE.color); texture(1, CAPTURE.depth);
                integer(lightProgram, "SceneColor", 0); integer(lightProgram, "SceneDepth", 1);
                integer(lightProgram, "LightCount", lightCount);
                scalar(lightProgram, "LightStrength", StarryRenderSettings.lightStrength);
                INVERSE.set(projection).mul(RenderSystem.getModelViewMatrix()).mul(cpuView).invert().get(MATRIX);
                GL20.glUniformMatrix4fv(location(lightProgram,"InverseViewProjection"),false,MATRIX);
                GL20.glUniform4fv(location(lightProgram,"LightPosRadius"),LIGHT_POSITION);
                GL20.glUniform4fv(location(lightProgram,"LightColorEnergy"),LIGHT_COLOR);
                GL11.glDrawArrays(GL11.GL_TRIANGLES,0,3);
                lightingPasses++;
                diagnosticCompare(false);
            }
            status = "active";
            return true;
        } catch (RuntimeException error) {
            fail(error); return false;
        }
    }

    /** Re-render ONLY the scene's additive geometry into the isolated half-resolution emitter. */
    public static boolean beginEmission() {
        if (!captured || !StarryRenderSettings.bloomEnabled || StarryRenderSettings.bloomStrength <= 0 || bloomEnergy <= 0) return false;
        emissionState = new State();
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,EMITTER.framebuffer);
            GL11.glViewport(0,0,EMITTER.width,EMITTER.height);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glColorMask(true,true,true,true);
            GL30.glClearBufferfv(GL11.GL_COLOR,0,ZERO);
            RenderSystem.disableDepthTest(); RenderSystem.depthMask(false); RenderSystem.disableCull();
            RenderSystem.enableBlend(); RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA,GL11.GL_ONE,GL11.GL_ONE,GL11.GL_ONE_MINUS_SRC_ALPHA);
            bindEmission();
            return true;
        } catch (RuntimeException error) {
            emissionState.close(); emissionState = null; fail(error); return false;
        }
    }

    public static void bindEmission() {
        emission.m_173350_("SceneDepth",CAPTURE.depth);
        emission.m_173348_("TargetSize").m_7971_(EMITTER.width,EMITTER.height);
        RenderSystem.setShader(() -> emission);
    }

    public static void endEmission() {
        if (emissionState == null) return;
        emissionState.close(); emissionState = null;
        try (State ignored = new State()) {
            fullscreen(BLUR_A.framebuffer,BLUR_A.width,BLUR_A.height,blurProgram);
            texture(0,EMITTER.color); integer(blurProgram,"Source",0);
            GL20.glUniform2f(location(blurProgram,"TexelStep"),1f/BLUR_A.width,0);
            GL11.glDrawArrays(GL11.GL_TRIANGLES,0,3);
            fullscreen(BLUR_B.framebuffer,BLUR_B.width,BLUR_B.height,blurProgram);
            texture(0,BLUR_A.color);
            GL20.glUniform2f(location(blurProgram,"TexelStep"),0,1f/BLUR_B.height);
            GL11.glDrawArrays(GL11.GL_TRIANGLES,0,3);
            fullscreen(mainFramebuffer,width,height,compositeProgram);
            diagnosticRead(true);
            texture(0,BLUR_B.color); integer(compositeProgram,"Bloom",0);
            scalar(compositeProgram,"BloomStrength",StarryRenderSettings.bloomStrength*bloomEnergy);
            RenderSystem.enableBlend(); RenderSystem.blendFuncSeparate(GL11.GL_ONE,GL11.GL_ONE,GL11.GL_ZERO,GL11.GL_ONE);
            GL11.glDrawArrays(GL11.GL_TRIANGLES,0,3);
            bloomPasses++;
            diagnosticCompare(true);
        } catch (RuntimeException error) { fail(error); }
    }

    public static void clear() {
        captured = false;
        if (RenderSystem.isOnRenderThread()) releaseTargets();
        else RenderSystem.recordRenderCall(StarryPostProcess::releaseTargets);
    }
    private static void fail(RuntimeException error) {
        failed = true; captured = false; status = "runtime fallback"; lastFailure = error.toString();
        releaseTargets();
        LOGGER.warn("[StarryVFX] Post processing stopped; direct scene rendering remains available",error);
    }
    private static void ensureTargets(int w,int h,int format) {
        if (CAPTURE.framebuffer != 0 && width == w && height == h && depthFormat == format
                && (depthBits == 0 || (depthCopyBits == depthBits && depthCopyComponentType == depthComponentType))) return;
        releaseTargets(); width = w; height = h; depthFormat = format;
        reallocations++;
        CAPTURE.create(w,h,GL11.GL_RGBA8,format);
        depthCopyFormat = format;
        depthCopyBits = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,
                GL30.GL_DEPTH_ATTACHMENT,GL30.GL_FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE);
        depthCopyComponentType = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,
                GL30.GL_DEPTH_ATTACHMENT,GL30.GL_FRAMEBUFFER_ATTACHMENT_COMPONENT_TYPE);
        if(depthBits > 0 && (depthCopyBits != depthBits || depthCopyComponentType != depthComponentType)) {
            throw new IllegalStateException("Depth capture precision/type differs from source: " + depthDescription());
        }
        EMITTER.create(Math.max(1,w/2),Math.max(1,h/2),GL30.GL_RGBA16F,0);
        BLUR_A.create(Math.max(1,w/4),Math.max(1,h/4),GL30.GL_RGBA16F,0);
        BLUR_B.create(Math.max(1,w/4),Math.max(1,h/4),GL30.GL_RGBA16F,0);
    }
    private static void releaseTargets() { CAPTURE.close(); EMITTER.close(); BLUR_A.close(); BLUR_B.close(); diagnosticBefore=diagnosticAfter=null; }
    private static void diagnosticRead(boolean before) {
        if(!diagnosticFrame)return;
        int bytes=width*height*4;
        if(diagnosticBefore==null || diagnosticBefore.capacity()<bytes) {
            diagnosticBefore=org.lwjgl.BufferUtils.createByteBuffer(bytes);
            diagnosticAfter=org.lwjgl.BufferUtils.createByteBuffer(bytes);
        }
        java.nio.ByteBuffer buffer=before?diagnosticBefore:diagnosticAfter;buffer.clear();
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,mainFramebuffer);
        GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER,0);
        GL11.glReadPixels(0,0,width,height,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,buffer);
    }
    private static void diagnosticCompare(boolean bloom) {
        if(!diagnosticFrame)return;
        diagnosticRead(false);double sum=0,maximum=0;
        for(int y=0;y<36;y++)for(int x=0;x<64;x++) {
            int p=((Math.min(height-1,(int)((y+.5)*height/36)))*width+Math.min(width-1,(int)((x+.5)*width/64)))*4;
            for(int c=0;c<3;c++) {
                double delta=Math.max(0,(diagnosticAfter.get(p+c)&255)-(diagnosticBefore.get(p+c)&255))/255.0;
                sum+=delta;maximum=Math.max(maximum,delta);
            }
        }
        diagnosticSamples+=64*36;
        if(bloom){diagnosticBloomDelta+=sum;diagnosticBloomMax=Math.max(diagnosticBloomMax,maximum);}
        else {diagnosticLightDelta+=sum;diagnosticLightMax=Math.max(diagnosticLightMax,maximum);}
    }
    private static int currentDepthFormat() {
        int type=GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_DEPTH_ATTACHMENT,GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        int name=GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_DEPTH_ATTACHMENT,GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        boolean changed = name != depthAttachmentId || type != depthAttachmentType;
        depthAttachmentType=type; depthAttachmentId=name;
        if(type!=GL11.GL_TEXTURE && type!=GL30.GL_RENDERBUFFER) {
            depthRawFormat=depthBits=depthComponentType=0; return 0;
        }
        depthBits=GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_DEPTH_ATTACHMENT,GL30.GL_FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE);
        depthComponentType=GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_DEPTH_ATTACHMENT,GL30.GL_FRAMEBUFFER_ATTACHMENT_COMPONENT_TYPE);
        int format;
        if(type==GL11.GL_TEXTURE) {
            texture(1,name); format=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_INTERNAL_FORMAT);
        } else if(type==GL30.GL_RENDERBUFFER) {
            int previous=GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER,name);
            format=GL30.glGetRenderbufferParameteri(GL30.GL_RENDERBUFFER,GL30.GL_RENDERBUFFER_INTERNAL_FORMAT);
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER,previous);
        } else { depthRawFormat=0; return 0; }
        depthRawFormat=format;
        if(changed && Boolean.getBoolean("starry.native.enabled"))LOGGER.info("[StarryVFX] Source depth {}",depthDescription());
        // Vanilla 1.20.1 RenderTarget requests UNSIZED DEPTH_COMPONENT / FLOAT. NVIDIA may
        // return 6402 here even though the attachment has a concrete normalized bit depth.
        // Repeat its exact allocation request; ensureTargets verifies real attachment bits/type.
        if(format==GL11.GL_DEPTH_COMPONENT || format==GL30.GL_DEPTH_STENCIL)return format;
        return format==GL14.GL_DEPTH_COMPONENT16 || format==GL14.GL_DEPTH_COMPONENT24 || format==GL14.GL_DEPTH_COMPONENT32
                || format==GL30.GL_DEPTH_COMPONENT32F || format==GL30.GL_DEPTH24_STENCIL8 || format==GL30.GL_DEPTH32F_STENCIL8 ? format : 0;
    }
    private static boolean shaderPackEnabled() {
        if (!irisResolved) {
            irisResolved = true;
            try {
                Class<?> api=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi=api.getMethod("getInstance").invoke(null);
                irisEnabled=api.getMethod("isShaderPackInUse");
            } catch (ClassNotFoundException absent) { return false; }
            catch (ReflectiveOperationException | LinkageError error) { irisUncertain=true; status="shader API fallback"; return true; }
        }
        if(irisUncertain)return true;
        if (irisEnabled==null) return false;
        try { return Boolean.TRUE.equals(irisEnabled.invoke(irisApi)); }
        catch (ReflectiveOperationException | LinkageError error) { return true; }
    }
    private static void fullscreen(int framebuffer,int w,int h,int program) {
        ShaderInstance current=RenderSystem.getShader(); if(current!=null)current.m_173362_();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,framebuffer); GL11.glViewport(0,0,w,h);
        GL11.glDisable(GL11.GL_SCISSOR_TEST); GL11.glColorMask(true,true,true,true);
        RenderSystem.disableDepthTest(); RenderSystem.depthMask(false); RenderSystem.disableCull(); RenderSystem.disableBlend();
        RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
        GlStateManager._glUseProgram(program); GlStateManager._glBindVertexArray(fullscreenVao);
    }
    private static void texture(int unit,int id) { RenderSystem.activeTexture(GL13.GL_TEXTURE0+unit); RenderSystem.bindTexture(id); }
    private static int location(int program,String name) { return GL20.glGetUniformLocation(program,name); }
    private static void integer(int p,String n,int v) { GL20.glUniform1i(location(p,n),v); }
    private static void scalar(int p,String n,float v) { GL20.glUniform1f(location(p,n),v); }
    static String read(ResourceProvider provider,String name) throws IOException {
        try(Reader reader=provider.m_215597_(new ResourceLocation("vangogh","shaders/core/"+name))) {
            StringWriter text=new StringWriter(); reader.transferTo(text); return text.toString();
        }
    }
    static int link(String vertex,String fragment) {
        int v=0,f=0,p=0;
        try {
            v=compile(GL20.GL_VERTEX_SHADER,vertex); f=compile(GL20.GL_FRAGMENT_SHADER,fragment);
            p=GL20.glCreateProgram(); GL20.glAttachShader(p,v); GL20.glAttachShader(p,f); GL20.glLinkProgram(p);
            if(GL20.glGetProgrami(p,GL20.GL_LINK_STATUS)==0)throw new IllegalStateException(GL20.glGetProgramInfoLog(p));
            return p;
        } catch(RuntimeException e) { if(p!=0)GL20.glDeleteProgram(p); throw e; }
        finally { if(v!=0)GL20.glDeleteShader(v); if(f!=0)GL20.glDeleteShader(f); }
    }
    private static int compile(int type,String source) {
        int shader=GL20.glCreateShader(type); GL20.glShaderSource(shader,source); GL20.glCompileShader(shader);
        if(GL20.glGetShaderi(shader,GL20.GL_COMPILE_STATUS)==0) {
            String error=GL20.glGetShaderInfoLog(shader); GL20.glDeleteShader(shader); throw new IllegalStateException(error);
        }
        return shader;
    }
    private static void deletePrograms() {
        if(lightProgram!=0)GL20.glDeleteProgram(lightProgram); if(blurProgram!=0)GL20.glDeleteProgram(blurProgram);
        if(compositeProgram!=0)GL20.glDeleteProgram(compositeProgram); if(fullscreenVao!=0)GL30.glDeleteVertexArrays(fullscreenVao);
        lightProgram=blurProgram=compositeProgram=fullscreenVao=0;
    }
    private static final class EmissionProgram extends ShaderInstance {
        EmissionProgram(ResourceProvider provider)throws IOException { super(provider,"vangogh:starry_post_emission",DefaultVertexFormat.f_85819_); }
        @Override public void m_173363_() {
            super.m_173363_(); RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA,GL11.GL_ONE,GL11.GL_ONE,GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
    }
    private static final class Target {
        int framebuffer,color,depth,width,height;
        void create(int w,int h,int colorFormat,int depthFormat) {
            width=w; height=h; framebuffer=GL30.glGenFramebuffers(); GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,framebuffer);
            color=createTexture(w,h,colorFormat,GL11.GL_RGBA,colorFormat==GL30.GL_RGBA16F?GL11.GL_FLOAT:GL11.GL_UNSIGNED_BYTE,GL11.GL_LINEAR);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,GL30.GL_COLOR_ATTACHMENT0,GL11.GL_TEXTURE_2D,color,0);
            if(depthFormat!=0) {
                boolean stencil=depthFormat==GL30.GL_DEPTH_STENCIL||depthFormat==GL30.GL_DEPTH24_STENCIL8||depthFormat==GL30.GL_DEPTH32F_STENCIL8;
                int type=stencil?(depthFormat==GL30.GL_DEPTH32F_STENCIL8?GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV:GL30.GL_UNSIGNED_INT_24_8):GL11.GL_FLOAT;
                depth=createTexture(w,h,depthFormat,stencil?GL30.GL_DEPTH_STENCIL:GL11.GL_DEPTH_COMPONENT,type,GL11.GL_NEAREST);
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,stencil?GL30.GL_DEPTH_STENCIL_ATTACHMENT:GL30.GL_DEPTH_ATTACHMENT,GL11.GL_TEXTURE_2D,depth,0);
            }
            if(GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER)!=GL30.GL_FRAMEBUFFER_COMPLETE)throw new IllegalStateException("Incomplete Starry post framebuffer");
        }
        void close() {
            if(framebuffer!=0)GL30.glDeleteFramebuffers(framebuffer); if(color!=0)GlStateManager._deleteTexture(color); if(depth!=0)GlStateManager._deleteTexture(depth);
            framebuffer=color=depth=width=height=0;
        }
        private static int createTexture(int w,int h,int internal,int format,int type,int filter) {
            int id=GL11.glGenTextures(); texture(0,id);
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER,0);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,filter); GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,filter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_S,GL12.GL_CLAMP_TO_EDGE); GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_T,GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D,0,internal,w,h,0,format,type,0L); return id;
        }
    }

    /** Restores actual nested framebuffer, two texture units, viewport and the host renderer state. */
    static final class State implements AutoCloseable {
        final int drawFramebuffer=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING),readFramebuffer=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        final int program=GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM),vao=GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING),array=GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        final int active=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE),depthFunc=GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        final int pixelPack=GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING),pixelUnpack=GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
        final int src=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),dst=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),srcA=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),dstA=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        final int equation=GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB),equationA=GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        final boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),cull=GL11.glIsEnabled(GL11.GL_CULL_FACE),blend=GL11.glIsEnabled(GL11.GL_BLEND),scissor=GL11.glIsEnabled(GL11.GL_SCISSOR_TEST),mask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        final int[] viewport=new int[4],textures=new int[2],shaderTextures={RenderSystem.getShaderTexture(0),RenderSystem.getShaderTexture(1)};
        final byte[] colorMask=new byte[4];
        final ShaderInstance shader=RenderSystem.getShader();
        State() {
            GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
            try(org.lwjgl.system.MemoryStack stack=org.lwjgl.system.MemoryStack.stackPush()) {
                java.nio.ByteBuffer bytes=stack.malloc(4); GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK,bytes); bytes.get(colorMask);
            }
            for(int i=0;i<2;i++){RenderSystem.activeTexture(GL13.GL_TEXTURE0+i);textures[i]=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);}
            RenderSystem.activeTexture(active);
        }
        public void close() {
            ShaderInstance current=RenderSystem.getShader(); if(current!=null)current.m_173362_();
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,drawFramebuffer); GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,readFramebuffer);
            GL11.glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
            GL11.glColorMask(colorMask[0]!=0,colorMask[1]!=0,colorMask[2]!=0,colorMask[3]!=0);
            if(scissor)GL11.glEnable(GL11.GL_SCISSOR_TEST);else GL11.glDisable(GL11.GL_SCISSOR_TEST);
            RenderSystem.depthMask(mask);RenderSystem.depthFunc(depthFunc);
            if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
            if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
            RenderSystem.blendFuncSeparate(src,dst,srcA,dstA);RenderSystem.blendEquation(equation);
            if(equationA!=equation)GL20.glBlendEquationSeparate(equation,equationA);
            if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
            for(int i=0;i<2;i++){RenderSystem.setShaderTexture(i,shaderTextures[i]);texture(i,textures[i]);}
            RenderSystem.activeTexture(active);RenderSystem.setShader(()->shader);
            BufferUploader.m_231208_();GlStateManager._glBindVertexArray(vao);GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER,array);GlStateManager._glUseProgram(program);
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER,pixelPack);GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER,pixelUnpack);
        }
    }
}
