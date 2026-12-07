package com.immortaladdon.starrynative;

import com.immortaladdon.vangogh.PaintVfxNetwork;
import com.immortaladdon.vangogh.VgBuffs;
import com.immortaladdon.vangogh.VgPassive;
import com.immortaladdon.vangogh.VgProf;
import com.immortaldlc.core.DlcBuffs;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/** Optional native test helper. Only the probe's existing TEST platform/player are touched. */
public final class PaintNativeCases {
    private static Mob target;
    private static int savedPigment;
    private static boolean started, restored;
    private static final List<Map<String, Object>> STATES = new ArrayList<>();
    private PaintNativeCases() { }

    /** Called by the parent probe once per server tick, using its local 0..220 combat window. */
    public static boolean run(ServerPlayer p, int tick) {
        if (tick < 0 || tick > 220) return restored;
        try {
            if (tick == 0) {
                savedPigment = VgProf.pigment(p); started = true;
                Entity created = BuiltInRegistries.f_256780_.m_7745_(new ResourceLocation("minecraft", "cow")).m_20615_(p.m_9236_());
                if (!(created instanceof Mob mob)) throw new IllegalStateException("Native paint target is not a real mob");
                target = mob; target.m_21557_(true); target.m_6842_(true); target.m_20242_(true);
                target.m_6034_(p.m_20185_() + .8, p.m_20186_(), p.m_20189_() + 3.5);
                if (!p.m_284548_().m_7967_(target)) throw new IllegalStateException("Native paint target failed to spawn");
                VgProf.setPigment(p, 0); apply(p, 1, 10, tick, "blue_one");
                StarryNativeProbe.report("combatScope", "one temporary invulnerable cow on existing TEST platform; actual DlcBuffs + production VgPassive.detonate + optional packets; combat damage and low-health talent trigger not asserted");
            }
            if (tick == 10) { apply(p, 4, 10, tick, "blue_four"); PaintVfxNetwork.portrait(p); }
            if (tick == 20) apply(p, VgPassive.cap(p), 10, tick, "blue_actual_cap");
            if (tick == 35) { VgProf.setPigment(p, 80); snapshot(p, tick, "yellow_dynamic_same_actual_layers"); }
            if (tick == 45) apply(p, 12, 10, tick, "yellow_twelve");
            if (tick == 60) {
                VgProf.setPigment(p, 0);
                if (!VgPassive.detonate(p, target)) throw new IllegalStateException("Native blue detonate rejected");
                require(DlcBuffs.level(target, VgBuffs.PAINT) == 0, "blue detonate clears actual paint");
                snapshot(p, tick, "blue_production_detonate");
                StarryNativeProbe.report("combatBlueProductionDetonate", true);
            }
            if (tick == 90) { VgProf.setPigment(p, 80); apply(p, VgPassive.cap(p), 10, tick, "yellow_actual_cap_again"); }
            if (tick == 100) {
                if (!VgPassive.detonate(p, target)) throw new IllegalStateException("Native yellow detonate rejected");
                require(DlcBuffs.level(target, VgBuffs.PAINT) == 0, "yellow detonate clears actual paint");
                snapshot(p, tick, "yellow_production_detonate");
                PaintVfxNetwork.cafe(p);
                StarryNativeProbe.report("combatYellowProductionDetonate", true);
                StarryNativeProbe.report("combatPortraitCafeScope", "production visual packet methods invoked; natural below-40%-health and shop-node triggers not exercised");
            }
            if (tick == 140) { VgProf.setPigment(p, 0); apply(p, 3, .5, tick, "short_real_buff_for_expiry"); }
            if (tick == 155) { require(DlcBuffs.level(target, VgBuffs.PAINT) == 0, "actual short paint expired"); snapshot(p, tick, "actual_buff_expired"); }
            if (tick == 180) { target.m_146870_(); target = null; StarryNativeProbe.report("combatTemporaryMobDiscarded", true); }
            if (tick == 200) {
                VgProf.setPigment(p, savedPigment); restored = true;
                StarryNativeProbe.report("combatPigmentRestored", VgProf.pigment(p) == savedPigment);
                StarryNativeProbe.report("combatNativeCasesComplete", true);
            }
            return restored && tick >= 220;
        } catch (Throwable failure) {
            if (target != null) { target.m_146870_(); target = null; }
            if (started && !restored) { VgProf.setPigment(p, savedPigment); restored = true; }
            throw failure instanceof RuntimeException runtime ? runtime : new RuntimeException(failure);
        }
    }
    private static void apply(ServerPlayer p, int layers, double seconds, int tick, String state) {
        DlcBuffs.remove(target, VgBuffs.PAINT);
        require(DlcBuffs.apply(target, VgBuffs.PAINT, seconds, layers), "real paint apply " + state);
        require(DlcBuffs.level(target, VgBuffs.PAINT) == layers, "real layer count " + state);
        PaintVfxNetwork.mark(p, target); snapshot(p, tick, state);
    }
    private static void snapshot(ServerPlayer p, int tick, String name) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("tick", tick); state.put("case", name); state.put("actualDlcBuffLayers", DlcBuffs.level(target, VgBuffs.PAINT));
        state.put("actualCap", VgPassive.cap(p)); state.put("pigment", VgProf.pigment(p)); state.put("yellow", VgProf.yellow(p));
        STATES.add(state); StarryNativeProbe.report("combatActualStates", STATES);
        StarryNativeProbe.log("PAINT_CASE " + state);
    }
    private static void require(boolean value, String why) { if (!value) throw new IllegalStateException(why); }
}
