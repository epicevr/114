package com.immortaladdon.starrynative;

import com.immortaladdon.vangogh.client.vfx.StarryDomainCanvas;
import com.immortaladdon.vangogh.client.vfx.StarryRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.file.Files;
import java.util.Arrays;

/** Real high-wall fixtures and stage-local colour/depth observations. Test mod only. */
@Mod.EventBusSubscriber(modid="starry_native_probe",value=Dist.CLIENT)
public final class EnclosureNativeCases {
    private static float[] before;
    private static long colorBefore;
    private static int observed,changed,depthErrors;
    private static Mob actor;
    private static int fullAudits,fullDepthErrors,entitySamples,entityVisible;
    private static final boolean[] audited=new boolean[5];
    private static float[] fullBefore;
    private static int auditStage,entityX,entityY;
    private static float entityBefore;
    private static boolean entityPending;
    static void setup(ServerPlayer p,int stage){
        if(actor!=null){actor.m_146870_();actor=null;}
        if(stage==1){
            actor=(Mob)BuiltInRegistries.f_256780_.m_7745_(new ResourceLocation("minecraft","cow")).m_20615_(p.m_9236_());
            actor.m_21557_(true);actor.m_6842_(true);actor.m_20242_(true);actor.m_6034_(2.5,251,4.5);
            if(!p.m_284548_().m_7967_(actor))throw new IllegalStateException("Enclosure actor fixture failed");
        }
        // Outside previous room fixtures: an opaque wall cuts through the main sky
        // and distant bright blocks would be visible through an open horizon.
        for(int x=-10;x<=-1;x++)for(int y=251;y<=266;y++)
            TerrainNativeCases.block(p,x,y,10,"quartz_bricks");
        for(int x=14;x<=18;x++)for(int y=251;y<=260;y++)
            TerrainNativeCases.block(p,x,y,19,"magenta_concrete");
        StarryNativeProbe.report("enclosureFixture","16m opaque wall at z10 x=-10..-1; magenta outside blocks at x14..18 z19");
    }
    private static float[] depth(){
        try(MemoryStack stack=MemoryStack.stackPush()){
            var b=stack.mallocFloat(64*36);GL11.glReadPixels(0,0,64,36,GL11.GL_DEPTH_COMPONENT,GL11.GL_FLOAT,b);
            float[] result=new float[64*36];b.get(result);return result;
        }
    }
    private static long color(){
        try(MemoryStack stack=MemoryStack.stackPush()){
            var b=stack.malloc(64*36*4);GL11.glReadPixels(0,0,64,36,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,b);
            long h=0;while(b.hasRemaining())h=h*31+(b.get()&255);return h;
        }
    }
    private static float[] fullDepth(){
        int[] viewport=new int[4];GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
        float[] result=new float[viewport[2]*viewport[3]];
        var data=org.lwjgl.system.MemoryUtil.memAllocFloat(result.length);
        try{
            GL11.glReadPixels(0,0,viewport[2],viewport[3],GL11.GL_DEPTH_COMPONENT,GL11.GL_FLOAT,data);data.get(result);
        }finally{org.lwjgl.system.MemoryUtil.memFree(data);}
        return result;
    }
    private static float depthAt(int x,int y){
        try(MemoryStack stack=MemoryStack.stackPush()){
            var data=stack.mallocFloat(1);GL11.glReadPixels(x,y,1,1,GL11.GL_DEPTH_COMPONENT,GL11.GL_FLOAT,data);return data.get(0);
        }
    }
    private static void capture(String name){
        try{
            var folder=StarryNativeProbe.OUT.resolve("enclosure");Files.createDirectories(folder);
            try(var image=Screenshot.m_92279_(Minecraft.m_91087_().m_91385_())){image.m_85066_(folder.resolve(name+".png"));}
        }catch(Exception error){throw new RuntimeException(error);}
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void before(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS)return;
        double age=StarryRenderer.localAgeTicks();int stage=StarryNativeProbe.stage;
        if(stage==1&&age>110&&age<145){
            var camera=event.getCamera().m_90583_();
            Vector4f point=new Vector4f((float)(2.5-camera.f_82479_),(float)(251.7-camera.f_82480_),(float)(4.5-camera.f_82481_),1);
            new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(event.getPoseStack().m_85850_().m_252922_()).transform(point);
            int[] viewport=new int[4];GL11.glGetIntegerv(GL11.GL_VIEWPORT,viewport);
            entityX=(int)((point.x/point.w*.5+.5)*viewport[2]);entityY=(int)((point.y/point.w*.5+.5)*viewport[3]);
            entityPending=point.w>0&&entityX>=0&&entityY>=0&&entityX<viewport[2]&&entityY<viewport[3];
            if(entityPending)entityBefore=depthAt(entityX,entityY);
        }
        if(age<150)return;
        before=depth();colorBefore=color();
        // Audit the first available mature frame in each stage. A ten-tick upper
        // bound can be skipped during screenshot I/O or a client/server catch-up.
        if(stage>=1&&stage<=4&&!audited[stage]){
            audited[stage]=true;auditStage=stage;fullBefore=fullDepth();capture("stage"+stage+"-before-canvas");
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void after(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS||before==null)return;
        observed++;if(color()!=colorBefore)changed++;
        if(!Arrays.equals(before,depth()))depthErrors++;
        if(fullBefore!=null){
            fullAudits++;if(!Arrays.equals(fullBefore,fullDepth()))fullDepthErrors++;
            capture("stage"+auditStage+"-after-canvas");fullBefore=null;
        }
        before=null;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void entities(RenderLevelStageEvent event){
        // Entity buffers can still be deferred at AFTER_ENTITIES. Observe after
        // particles, when their opaque batches have reached the terrain target.
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES||!entityPending)return;
        entitySamples++;if(depthAt(entityX,entityY)<entityBefore-0.00001f)entityVisible++;
        entityPending=false;
    }
    static boolean finish(){
        StarryNativeProbe.report("canvasDraws",StarryDomainCanvas.draws);
        StarryNativeProbe.report("canvasFailure",StarryDomainCanvas.failure);
        StarryNativeProbe.report("canvasStageObservations",observed);
        StarryNativeProbe.report("canvasChangedColourFrames",changed);
        StarryNativeProbe.report("canvasDepthMutationFrames",depthErrors);
        StarryNativeProbe.report("canvasTargetsReleased",!StarryDomainCanvas.allocated());
        StarryNativeProbe.report("canvasFullDepthAudits",fullAudits);
        StarryNativeProbe.report("canvasFullDepthMutationFrames",fullDepthErrors);
        StarryNativeProbe.report("canvasEntitySamples",entitySamples);
        StarryNativeProbe.report("canvasEntityVisibleSamples",entityVisible);
        StarryNativeProbe.report("canvasEntityFixtureRemoved",actor==null);
        return observed>20&&changed>20&&depthErrors==0&&StarryDomainCanvas.draws>20
            &&fullAudits==4&&fullDepthErrors==0&&entityVisible>10&&actor==null
            &&StarryDomainCanvas.failure.isEmpty()&&!StarryDomainCanvas.allocated();
    }
}
