package com.immortaladdon.vangogh.client.vfx;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/** The shared pigment atlas needs minification filtering, including oblique ground views.
 * Mips stop at 8px footprints; atlas regions have at least 12px protected borders. */
public final class StarryPaintTexture {
    private static int prepared=-1;
    private StarryPaintTexture(){}
    public static void invalidate(){prepared=-1;}
    public static void prepare(ResourceLocation location){
        var texture=Minecraft.m_91087_().m_91097_().m_118506_(location);
        int id=texture.m_117963_();
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(id);
        if(prepared==id)return;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL12.GL_TEXTURE_MAX_LEVEL,3);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        texture.m_117960_(true,true);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_S,GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_T,GL12.GL_CLAMP_TO_EDGE);
        if(GL.getCapabilities().GL_EXT_texture_filter_anisotropic){
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D,0x84FE,Math.min(8,GL11.glGetFloat(0x84FF)));
        }
        prepared=id;
    }
}
