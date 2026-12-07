package com.immortaladdon.starrynative;

import com.immortaladdon.vangogh.VgDomain;
import com.immortaladdon.vangogh.client.vfx.StarryRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import java.lang.reflect.Field;
import java.util.Map;

/** Coverage injection belongs only to this test mod; production has no force-on setting. */
final class EasterNativeCases {
    static final int[] samples=new int[5];
    static final boolean[] heartbeat=new boolean[5];
    static Field field(Class<?> c,String name)throws Exception{Field f=c.getDeclaredField(name);f.setAccessible(true);return f;}
    static void beforeBegin(ServerPlayer p,int stage){p.m_284548_().m_8615_((stage&1)==0?18000L:6000L);}
    static void afterBegin(ServerPlayer p,int stage)throws Exception{
        Object d=VgDomain.active(p).get(p.m_20148_());
        int expected=(stage&1)==0?1:2;
        Field portrait=field(d.getClass(),"portrait");int rolled=portrait.getInt(d);
        if(rolled!=0&&rolled!=expected)throw new AssertionError("Actual server lottery selected wrong daylight variant");
        StarryNativeProbe.report("easterActualLotteryStage"+stage,rolled);
        long seed=field(d.getClass(),"seed").getLong(d);
        if(VgDomain.begin(p,1)||portrait.getInt(d)!=rolled||field(d.getClass(),"seed").getLong(d)!=seed)
            throw new AssertionError("Rejected duplicate cast changed lottery or seed");
        // Ensure visible coverage without changing the real random source or shipped classes.
        portrait.setInt(d,expected);
        var sync=VgDomain.class.getDeclaredMethod("syncVfx",ServerPlayer.class,d.getClass(),long.class);sync.setAccessible(true);
        sync.invoke(null,p,d,p.m_9236_().m_46467_());
        StarryNativeProbe.report("easterForcedCoverageStage"+stage,expected);
    }
    static void observe()throws Exception{
        int stage=StarryNativeProbe.stage;double age=StarryRenderer.localAgeTicks();
        if(stage<1||stage>4||age<100||age>280)return;
        Minecraft mc=Minecraft.m_91087_();
        Map<?,?> instances=(Map<?,?>)field(StarryRenderer.class,"INSTANCES").get(null);
        Object i=instances.get(mc.f_91074_.m_20148_());if(i==null)return;
        int expected=(stage&1)==0?1:2;
        if(field(i.getClass(),"portrait").getInt(i)!=expected)throw new AssertionError("Client lost server portrait");
        samples[stage]++;
        if(!heartbeat[stage]){
            StarryRenderer.receive(mc.f_91074_.m_20148_(),field(i.getClass(),"seed").getLong(i),
                    field(i.getClass(),"x").getDouble(i),field(i.getClass(),"y").getDouble(i),field(i.getClass(),"z").getDouble(i),
                    field(i.getClass(),"yaw").getFloat(i),field(i.getClass(),"radius").getFloat(i),
                    (int)field(i.getClass(),"age").getDouble(i),field(i.getClass(),"duration").getInt(i),false);
            if(field(i.getClass(),"portrait").getInt(i)!=expected)throw new AssertionError("Legacy heartbeat reset portrait");
            heartbeat[stage]=true;
        }
    }
    static boolean finish(){
        boolean pass=true;for(int s=1;s<=4;s++)pass&=samples[s]>20&&heartbeat[s];
        try {
            Minecraft mc=Minecraft.m_91087_();
            Map<?,?> instances=(Map<?,?>)field(StarryRenderer.class,"INSTANCES").get(null);
            for(int portrait=1;portrait<=2;portrait++){
                String command="starryvfx easter "+(portrait==1?"night":"day");
                if(!net.minecraftforge.client.ClientCommandHandler.runCommand(command))throw new AssertionError("Command not consumed: "+command);
                Object preview=instances.get(mc.f_91074_.m_20148_());
                if(preview==null||!field(preview.getClass(),"preview").getBoolean(preview)
                        ||field(preview.getClass(),"portrait").getInt(preview)!=portrait
                        ||field(preview.getClass(),"yellow").getBoolean(preview)!=(portrait==2))
                    throw new AssertionError("Wrong command preview state: "+command);
            }
            if(!net.minecraftforge.client.ClientCommandHandler.runCommand("starryvfx stop"))throw new AssertionError("Stop not consumed");
            Object preview=instances.get(mc.f_91074_.m_20148_());
            if(field(preview.getClass(),"exitClock").getLong(preview)<0)throw new AssertionError("Stop did not start fade");
            StarryRenderer.clear();
            StarryNativeProbe.report("easterActualClientCommands",java.util.List.of("starryvfx easter night","starryvfx easter day","starryvfx stop"));
            StarryNativeProbe.report("easterCommandsPassed",true);
        } catch(Exception e){throw new RuntimeException(e);}
        StarryNativeProbe.report("easterClientSamples",samples);
        StarryNativeProbe.report("easterLegacyHeartbeatPreserved",heartbeat);
        StarryNativeProbe.report("easterPassed",pass);return pass;
    }
}
