package com.immortaladdon.starrynative;

import com.google.gson.GsonBuilder;
import com.immortaladdon.vangogh.VgDomain;
import com.immortaladdon.vangogh.VgProf;
import com.mojang.logging.LogUtils;
import com.tearhpi.immortal.profession.ProfessionService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Separate, opt-in test mod. Never included in either distributable. */
@Mod("starry_native_probe")
@Mod.EventBusSubscriber(modid = "starry_native_probe")
public final class StarryNativeProbe {
    public static volatile int tick, stage;
    public static volatile boolean complete, failed;
    public static final boolean SHUTDOWN_ONLY = Boolean.getBoolean("starry.native.shutdownOnly");
    public static final Map<String, Object> REPORT = new LinkedHashMap<>();
    public static final Path OUT = Path.of(System.getProperty("starry.native.out")).toAbsolutePath().normalize();
    public StarryNativeProbe() {
        if (!Boolean.getBoolean("starry.native.enabled")) throw new IllegalStateException("Native probe must be explicitly enabled");
        report("scope", SHUTDOWN_ONLY ? "shutdown-lifecycle" : "blue-yellow-standard-low-and-combat");
        log("probe constructed; gameDir=" + System.getProperty("user.dir"));
    }
    public static synchronized void log(String text) {
        LogUtils.getLogger().info("[StarryNative] {}", text);
        try { Files.createDirectories(OUT); Files.writeString(OUT.resolve("probe-events.log"), text + "\n",
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    public static synchronized void report(String key, Object value) {
        REPORT.put(key, value);
        try { Files.createDirectories(OUT); Files.writeString(OUT.resolve("probe-result.json"),
                new GsonBuilder().setPrettyPrinting().create().toJson(REPORT)); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent event) {
        if (complete || event.phase != TickEvent.Phase.END) return;
        ServerPlayer p = event.getServer().m_6846_().m_11314_().stream().findFirst().orElse(null);
        if (p == null) return;
        tick++;
        try {
            if (tick == 30) {
                if (!VgProf.registered()) throw new IllegalStateException("Starry Painter profession registration missing");
                report("professionRegistered", true);
                boolean chosen = ProfessionService.choose(p, VgProf.PROFESSION);
                report("coreChooseAccepted", chosen);
                if (!chosen) {
                    log("core choose declined (READY/tutorial/existing-profession rules); assigning only the test player's existing Profession ordinal field");
                    ProfessionService.data(p).m_128405_("Profession", VgProf.PROFESSION.ordinal());
                    ProfessionService.sync(p);
                }
                if (!VgProf.is(p)) throw new IllegalStateException("Real framework profession selection failed");
                report("professionSelected", true);
                report("skillRangeAttribute", p.m_21133_(com.tearhpi.immortal.attribute.ModAttributes.IMMORTAL_PLAYER_SKILL_RANGE.get()));
                p.m_143403_(GameType.CREATIVE);
                p.m_8061_(EquipmentSlot.MAINHAND, ItemStack.f_41583_);
                p.m_8061_(EquipmentSlot.OFFHAND, ItemStack.f_41583_);
                net.minecraft.server.level.ServerLevel auditWorld = event.getServer().m_129783_();
                auditWorld.m_8615_(6000L);
                auditWorld.m_8606_(6000, 0, false, false);
                for (int x=-30;x<=30;x++) for(int z=-30;z<=30;z++)
                    auditWorld.m_7731_(new BlockPos(x,250,z), Blocks.f_50069_.m_49966_(), 3);
                for(int x=-12;x<=12;x++)for(int z=-12;z<=12;z++)for(int y=251;y<=256;y++)
                    auditWorld.m_7731_(new BlockPos(x,y,z),Blocks.f_50016_.m_49966_(),2);
                p.m_8999_(auditWorld, .5, 251, .5, 0, 0);
                report("worldSetup", "test overworld daytime6000 clear weather; production skill does not change time/weather");
                report("platform", "x,z=-20..20,y=250; player=0.5,251,0.5,yaw=0,pitch=0,FOV90");
                log("registered / selected / platform ready");
            }
            if(tick==75||(!SHUTDOWN_ONLY&&(tick==415||tick==755||tick==1095)))
                EasterNativeCases.beforeBegin(p,1+(tick-75)/340);
            if (tick == 80 || (!SHUTDOWN_ONLY && (tick == 420 || tick == 760 || tick == 1100))) {
                p.m_8999_(p.m_284548_(), .5, 251, .5, 0, 0);
                stage=1+(tick-80)/340;
                TerrainNativeCases.setup(p,stage);
                EnclosureNativeCases.setup(p,stage);
                boolean yellow=stage>=3;
                VgProf.setPigment(p, yellow?100:0);
                if (!VgDomain.begin(p, 1) || VgDomain.isYellow(p)!=yellow) throw new IllegalStateException("Domain colour mismatch");
                EasterNativeCases.afterBegin(p,stage);
                report("domainBeginStage"+stage, yellow?"yellow":"blue");
                log("real VgDomain.begin and starry_vfx network stage=" + stage);
            }
            if (!SHUTDOWN_ONLY && tick == 410) {
                p.m_284548_().m_8615_(18000L);
                report("lowStageDarkRoom", "existing test platform nighttime18000; standard stage daytime6000; production skill does not change time");
            }
            if (!SHUTDOWN_ONLY && tick == 750) p.m_284548_().m_8615_(6000L);
            int orbitTick = tick-(80+(stage-1)*340)-160;
            if (!SHUTDOWN_ONLY && orbitTick>=0 && orbitTick<=40 && orbitTick%2==0) {
                float yaw=orbitTick/40.0f*360;
                p.m_8999_(p.m_284548_(), .5, 251, .5, yaw, 0);
                log("idle camera orbit yaw="+yaw);
            }
            if (!SHUTDOWN_ONLY && stage>=1 && stage<=4 && orbitTick==132) {
                p.m_8999_(p.m_284548_(),.5,251,.5,0,-85);
                report("zenithStage"+stage,true);log("native depth review: pitch=-85 zenith stage="+stage);
            }
            if (!SHUTDOWN_ONLY && stage>=1 && stage<=4 && orbitTick==139)
                p.m_8999_(p.m_284548_(),.5,251,.5,0,0);
            if(!SHUTDOWN_ONLY && stage>=1 && stage<=4 && orbitTick==44)
                p.m_8999_(p.m_284548_(),.5,251,.5,0,35);
            if(!SHUTDOWN_ONLY)MaterialNativeCases.move(p,stage,orbitTick+160);
            if ((SHUTDOWN_ONLY && tick == 100) || (!SHUTDOWN_ONLY && (tick == 380 || tick == 720 || tick == 1060 || tick == 1400))) {
                VgDomain.abort(p);
                report("abortStage"+stage,true);
                log("domain stop requested");
            }
            if(!SHUTDOWN_ONLY && tick>=1440 && tick<=1660) {
                stage=5;
                if(tick==1440)p.m_8999_(p.m_284548_(),.5,251,.5,0,0);
                PaintNativeCases.run(p,tick-1440);
            }
            if (tick == (SHUTDOWN_ONLY ? 140 : 1700)) {
                report("serverDomainsRemaining", VgDomain.active(p).size());
                if (!VgDomain.active(p).isEmpty()) throw new IllegalStateException("Domain not cleaned before shutdown");
                stage = 6; complete = true; log("SERVER_SEQUENCE_DONE");
            }
        } catch (Throwable error) {
            failed = true; complete = true;
            report("failure", error.toString()); log("FAILED " + error);
            LogUtils.getLogger().error("[StarryNative] probe server failure", error);
        }
    }
}
