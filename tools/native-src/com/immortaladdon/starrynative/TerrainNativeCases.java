package com.immortaladdon.starrynative;

import com.immortaladdon.vangogh.client.vfx.StarryRenderer;
import com.immortaladdon.vangogh.vfx.StarryScene;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import java.lang.reflect.Field;
import java.util.Map;

/** Test-only real collision fixtures and observations of the production cache/anchor. */
final class TerrainNativeCases {
    static int lastJump=-1,lastCheck=-1,jumpFrames,roomFrames,groundSamples,invalidGround;
    static double anchorError,roofError;
    static final int[] stageSamples=new int[5];
    static final StarryScene sample=new StarryScene(1,12,0,true,false,false);
    static Object field(Object obj,String name)throws Exception{
        Field f=(obj instanceof Class<?> c?c:obj.getClass()).getDeclaredField(name);f.setAccessible(true);
        return f.get(obj instanceof Class<?>?null:obj);
    }
    static void block(ServerPlayer p,int x,int y,int z,String name){
        p.m_284548_().m_7731_(new BlockPos(x,y,z),ForgeRegistries.BLOCKS.getValue(new ResourceLocation("minecraft",name)).m_49966_(),2);
    }
    static void setup(ServerPlayer p,int stage){
        for(int x=-10;x<=10;x++)for(int z=-10;z<=10;z++)for(int y=251;y<=255;y++)block(p,x,y,z,"air");
        if(stage==1){
            for(int x=4;x<=9;x++)for(int z=-5;z<=5;z++)block(p,x,253,z,"quartz_block");
        } else if(stage==2){
            for(int x=-8;x<=8;x++)for(int z=-8;z<=8;z++){
                block(p,x,253,z,"quartz_block");
                if(Math.abs(x)==8||Math.abs(z)==8)for(int y=251;y<=252;y++)block(p,x,y,z,"quartz_block");
            }
            // Half-height indoor steps, plus a full step farther from the viewer.
            for(int z=2;z<=6;z++)for(int x=-6;x<=6;x++)block(p,x,251,z,z<4?"stone_slab":"quartz_block");
        } else {
            for(int z=2;z<=8;z++)for(int x=-8;x<=8;x++)block(p,x,251,z,z<4?"stone_slab":z<6?"stone_stairs":"quartz_block");
            for(int x=-8;x<=-6;x++)for(int z=-7;z<=-3;z++)block(p,x,250,z,"air");
        }
        StarryNativeProbe.report("terrainStage"+stage,stage==1?"jump next to low overhang":stage==2?"enclosed 2m room / slab and full step":stage==3?"slab / stair / full block / gap":"walking beside stepped ground and gap");
    }
    static void client(Minecraft mc){
        int stage=StarryNativeProbe.stage,t=StarryNativeProbe.tick-(80+(stage-1)*340);
        if(stage>=1&&stage<=3&&(t==210||t==235||t==260)&&lastJump!=StarryNativeProbe.tick){
            lastJump=StarryNativeProbe.tick;
            mc.f_91074_.m_20334_(0,.42,0);mc.f_91074_.m_6858_(false);
            StarryNativeProbe.log("terrain client jump stage="+stage+" tick="+t);
        }
    }
    static void inspect(Minecraft mc)throws Exception{
        int stage=StarryNativeProbe.stage,t=StarryNativeProbe.tick-(80+(stage-1)*340);
        if(stage<1||stage>4||t<180||t>290)return;
        Map<?,?> instances=(Map<?,?>)field(StarryRenderer.class,"INSTANCES");if(instances.isEmpty())return;
        Object i=instances.values().iterator().next();
        double y=(double)field(i,"y"),ox=(double)field(i,"renderX"),oz=(double)field(i,"renderZ"),oy=(double)field(i,"renderY");
        if(stage<=3 && mc.f_91074_.m_20186_()>251.1){jumpFrames++;anchorError=Math.max(anchorError,Math.abs(y-251));}
        if(stage==2){roomFrames++;roofError=Math.max(roofError,(double)field(i,"openSpace"));}
        if(lastCheck==StarryNativeProbe.tick||t%10!=0)return;lastCheck=StarryNativeProbe.tick;
        StarryScene.Ground ground=(StarryScene.Ground)field(i,"ground");
        StarryScene.Frame frame=sample.update(24,0,ground);
        for(int v=0;v<frame.alpha.vertexCount;v+=21){
            float[] a=frame.alpha.vertices;double x=0,z=0,py=0;
            for(int q=0;q<3;q++){int k=(v+q)*9;x+=a[k]/3.;py+=a[k+1]/3.;z+=a[k+2]/3.;}
            if(Math.hypot(x,z)>10.5 || a[v*9+8]+a[(v+1)*9+8]+a[(v+2)*9+8]<.0001)continue;
            // The early scene contains only ground paint. Test against actual game collisions,
            // with a very short downward ray: a diagonal bridge cannot hit a real block top.
            var hit=mc.f_91073_.m_45547_(new ClipContext(new Vec3(ox+x,oy+py+.005,oz+z),new Vec3(ox+x,oy+py-.06,oz+z),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,mc.f_91074_));
            groundSamples++;stageSamples[stage]++;
            if(hit.m_6662_()==HitResult.Type.MISS)invalidGround++;
        }
        if(stage==1){
            // The low overhang must continue to select its floor during a neighbouring jump.
            double under=ground.height(6.5-ox,.5-oz)+oy;
            if(Double.isFinite(under))anchorError=Math.max(anchorError,Math.abs(under-251));
        }
    }
    static boolean finish(){
        boolean pass=jumpFrames>10 && roomFrames>10 && groundSamples>100 && invalidGround==0 && anchorError<.02 && roofError<.01;
        for(int s=1;s<=4;s++)pass&=stageSamples[s]>20;
        StarryNativeProbe.report("terrainJumpFrames",jumpFrames);StarryNativeProbe.report("terrainRoomFrames",roomFrames);
        StarryNativeProbe.report("terrainGroundSamples",groundSamples);StarryNativeProbe.report("terrainInvalidGround",invalidGround);
        StarryNativeProbe.report("terrainAnchorMaxError",anchorError);StarryNativeProbe.report("terrainIndoorSceneryMax",roofError);
        StarryNativeProbe.report("terrainSamplesByStage",stageSamples);StarryNativeProbe.report("terrainPassed",pass);return pass;
    }
}
