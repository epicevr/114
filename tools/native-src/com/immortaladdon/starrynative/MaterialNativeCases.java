package com.immortaladdon.starrynative;

import com.immortaladdon.vangogh.client.vfx.StarryRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Test-only movement captures and observation of the actual production texture sampler. */
final class MaterialNativeCases {
    private static final Set<String> captures=new HashSet<>();
    private static boolean samplerChecked;
    private static int dropped;
    private static volatile String writeError="";
    private static final ThreadPoolExecutor writer=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(16),r->{Thread t=new Thread(r,"Starry test capture writer");t.setDaemon(true);return t;});
    static boolean capturing(){
        int stage=StarryNativeProbe.stage,t=StarryNativeProbe.tick-(80+(stage-1)*340);
        return (stage==4&&t>=205&&t<=282)||(stage==1&&t>=270&&t<=290);
    }
    static void move(ServerPlayer player,int stage,int t){
        if(stage==4 && t>=205 && t<=282){
            double phase=(t-205)/77.0;
            // Keep the feet on the flat part next to the real stair fixture. The domain
            // continues to follow the player through the production heartbeat/interpolation.
            player.m_8999_(player.m_284548_(),.5+2.4*Math.sin(phase*Math.PI*2),251,
                -1.5+1.2*Math.cos(phase*Math.PI*2),(float)(-32+64*phase),42);
        } else if(stage==1 && t>=270 && t<=290){
            double phase=(t-270)/20.0;
            player.m_8999_(player.m_284548_(),.5-1.5*phase,251,-.5,(float)(-12+24*phase),28);
        }
    }
    static void inspect(Minecraft mc)throws Exception{
        if(StarryRenderer.localAgeTicks()<0)return;
        if(!samplerChecked && StarryRenderer.localAgeTicks()>80){
            int active=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            int binding=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            int min,mag,max,mipWidth;
            try{
                int id=mc.m_91097_().m_118506_(new ResourceLocation("vangogh","textures/vfx/oil_atlas.png")).m_117963_();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D,id);
                min=GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER);
                mag=GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER);
                max=GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D,GL12.GL_TEXTURE_MAX_LEVEL);
                mipWidth=GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D,3,GL11.GL_TEXTURE_WIDTH);
            }finally{
                GL11.glBindTexture(GL11.GL_TEXTURE_2D,binding);GL13.glActiveTexture(active);
            }
            boolean passed=min==GL11.GL_LINEAR_MIPMAP_LINEAR && mag==GL11.GL_LINEAR && max==3 && mipWidth==256;
            StarryNativeProbe.report("materialSamplerMin",min);
            StarryNativeProbe.report("materialSamplerMag",mag);
            StarryNativeProbe.report("materialSamplerMaxLevel",max);
            StarryNativeProbe.report("materialMip3Width",mipWidth);
            StarryNativeProbe.report("materialSamplerPassed",passed);
            if(!passed)throw new IllegalStateException("Production texture mip/filter settings are inactive");
            samplerChecked=true;
        }
        int stage=StarryNativeProbe.stage,t=StarryNativeProbe.tick-(80+(stage-1)*340);
        if(!capturing())return;
        String name=String.format("motion-stage%d-t%03d",stage,t);
        if(!captures.add(name))return;
        var folder=StarryNativeProbe.OUT.resolve("motion");Files.createDirectories(folder);
        var image=Screenshot.m_92279_(mc.m_91385_());
        try{
            writer.execute(()->{try(image){image.m_85066_(folder.resolve(name+".png"));}
                catch(Exception error){writeError=error.toString();}});
        }catch(java.util.concurrent.RejectedExecutionException error){image.close();captures.remove(name);dropped++;}
    }
    static boolean finish()throws Exception{
        writer.shutdown();boolean done=writer.awaitTermination(20,TimeUnit.SECONDS);
        StarryNativeProbe.report("materialMotionCaptures",captures.size());
        StarryNativeProbe.report("materialMotionDropped",dropped);
        StarryNativeProbe.report("materialMotionWriteError",writeError);
        StarryNativeProbe.report("materialMotionWriterFinished",done);
        return samplerChecked&&done&&writeError.isEmpty()&&captures.size()>=40;
    }
}
