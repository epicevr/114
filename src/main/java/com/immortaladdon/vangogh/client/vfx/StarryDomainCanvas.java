package com.immortaladdon.vangogh.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.*;

/** Paints over terrain before entities. No bloom, colour capture or depth writes. */
@Mod.EventBusSubscriber(modid="vangogh",value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class StarryDomainCanvas {
    private static int program,vao,framebuffer,depth,width,height,format;
    private static final float[] matrix=new float[16];
    private static final ResourceLocation NIGHT=new ResourceLocation("vangogh","textures/vfx/easter/naiwa_night.png");
    private static final ResourceLocation DAY=new ResourceLocation("vangogh","textures/vfx/easter/naiwa_day.png");
    public static long draws;
    public static String failure="";
    private StarryDomainCanvas(){}
    @SubscribeEvent public static void register(RegisterShadersEvent event){
        try(StarryPostProcess.State ignored=new StarryPostProcess.State()){
            clear();if(program!=0)GL20.glDeleteProgram(program);if(vao!=0)GL30.glDeleteVertexArrays(vao);
            program=vao=0;failure="";
            program=StarryPostProcess.link(StarryPostProcess.read(event.getResourceProvider(),"starry_post_fullscreen.vsh"),
                StarryPostProcess.read(event.getResourceProvider(),"starry_canvas.fsh"));
            vao=GL30.glGenVertexArrays();
        }catch(Exception error){failure=error.toString();LogUtils.getLogger().warn("[StarryVFX] Canvas unavailable",error);}
    }
    public static void clear(){
        if(framebuffer!=0)GL30.glDeleteFramebuffers(framebuffer);
        if(depth!=0)GlStateManager._deleteTexture(depth);
        framebuffer=depth=width=height=format=0;
    }
    public static boolean allocated(){return depth!=0;}
    public static boolean draw(Matrix4f view,double cx,double cy,double cz,double radius,float yaw,
                               double age,double exit,float strength,boolean yellow){
        return draw(view,cx,cy,cz,radius,yaw,age,exit,strength,yellow,0);
    }
    public static boolean draw(Matrix4f view,double cx,double cy,double cz,double radius,float yaw,
                               double age,double exit,float strength,boolean yellow,int portrait){
        if(program==0||strength<=0)return false;
        try(StarryPostProcess.State state=new StarryPostProcess.State()){
            int main=Minecraft.m_91087_().m_91385_().f_83920_;
            if(state.drawFramebuffer!=main||GL11.glGetInteger(GL13.GL_SAMPLES)!=0)return false;
            int w=state.viewport[2],h=state.viewport[3];if(w<2||h<2)return false;
            int sourceFormat=depthFormat();
            if(sourceFormat==0)return false;
            if(width!=w||height!=h||format!=sourceFormat){
                clear();width=w;height=h;format=sourceFormat;
                framebuffer=GL30.glGenFramebuffers();GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,framebuffer);
                depth=GL11.glGenTextures();RenderSystem.activeTexture(GL13.GL_TEXTURE1);RenderSystem.bindTexture(depth);
                GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER,0);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_S,GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_T,GL12.GL_CLAMP_TO_EDGE);
                boolean stencil=format==GL30.GL_DEPTH_STENCIL||format==GL30.GL_DEPTH24_STENCIL8||format==GL30.GL_DEPTH32F_STENCIL8;
                int type=stencil?(format==GL30.GL_DEPTH32F_STENCIL8?GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV:GL30.GL_UNSIGNED_INT_24_8):GL11.GL_FLOAT;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D,0,format,w,h,0,stencil?GL30.GL_DEPTH_STENCIL:GL11.GL_DEPTH_COMPONENT,type,0L);
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,stencil?GL30.GL_DEPTH_STENCIL_ATTACHMENT:GL30.GL_DEPTH_ATTACHMENT,GL11.GL_TEXTURE_2D,depth,0);
                GL11.glDrawBuffer(GL11.GL_NONE);GL11.glReadBuffer(GL11.GL_NONE);
                if(GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER)!=GL30.GL_FRAMEBUFFER_COMPLETE)throw new IllegalStateException("Canvas depth target incomplete");
            }
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,main);GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,framebuffer);
            GL30.glBlitFramebuffer(0,0,w,h,0,0,w,h,GL11.GL_DEPTH_BUFFER_BIT,GL11.GL_NEAREST);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,main);
            var current=RenderSystem.getShader();if(current!=null)current.m_173362_();
            RenderSystem.disableDepthTest();RenderSystem.depthMask(false);RenderSystem.disableCull();
            RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GlStateManager._glUseProgram(program);GlStateManager._glBindVertexArray(vao);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            RenderSystem.bindTexture(Minecraft.m_91087_().m_91097_().m_118506_(new ResourceLocation("vangogh","textures/vfx/oil_atlas.png")).m_117963_());
            RenderSystem.activeTexture(GL13.GL_TEXTURE1);RenderSystem.bindTexture(depth);
            GL20.glUniform1i(at("PigmentAtlas"),0);GL20.glUniform1i(at("TerrainDepth"),1);
            // The enclosing state scope owns units 0/1; restore the extra unit locally.
            RenderSystem.activeTexture(GL13.GL_TEXTURE2);
            int previousPortrait=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            try {
                if(portrait!=0){
                    var texture=Minecraft.m_91087_().m_91097_().m_118506_(portrait==2?DAY:NIGHT);
                    RenderSystem.bindTexture(texture.m_117963_());
                    texture.m_117960_(true,false);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_S,GL12.GL_CLAMP_TO_EDGE);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_T,GL12.GL_CLAMP_TO_EDGE);
                }
                GL20.glUniform1i(at("EasterPortrait"),2);
            new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(view).invert().get(matrix);
            GL20.glUniformMatrix4fv(at("InverseClip"),false,matrix);
            GL20.glUniform3f(at("CameraPosition"),0,0,0);
            GL20.glUniform4f(at("DomainOriginRadius"),(float)cx,(float)cy,(float)cz,(float)radius);
            double entry=Math.max(0,Math.min(1,(age-20)/54.));entry=entry*entry*(3-2*entry);
            double cooling=exit*exit*(3-2*exit);
            GL20.glUniform4f(at("CanvasState"),(float)(entry*strength),(float)(yellow?1-cooling:0),(float)Math.toRadians(yaw),portrait);
            GL20.glUniform1f(at("PortraitReveal"),(float)Math.max(0,Math.min(1,(age-54)/36.)));
            GL11.glDrawArrays(GL11.GL_TRIANGLES,0,3);draws++;return true;
            } finally { RenderSystem.activeTexture(GL13.GL_TEXTURE2);RenderSystem.bindTexture(previousPortrait); }
        }catch(RuntimeException error){failure=error.toString();return false;}
    }
    private static int at(String name){return GL20.glGetUniformLocation(program,name);}
    private static int depthFormat(){
        int type=GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_DEPTH_ATTACHMENT,GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        int id=GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_DEPTH_ATTACHMENT,GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        if(type==GL11.GL_TEXTURE){RenderSystem.activeTexture(GL13.GL_TEXTURE1);RenderSystem.bindTexture(id);return GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,0,GL11.GL_TEXTURE_INTERNAL_FORMAT);}
        if(type==GL30.GL_RENDERBUFFER){int old=GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER,id);
            int result=GL30.glGetRenderbufferParameteri(GL30.GL_RENDERBUFFER,GL30.GL_RENDERBUFFER_INTERNAL_FORMAT);GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER,old);return result;}
        return 0;
    }
}
