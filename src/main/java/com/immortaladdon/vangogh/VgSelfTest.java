package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcBuffs;
import com.immortaldlc.core.DlcEffects;
import com.immortaldlc.core.DlcStats;
import com.tearhpi.immortal.attribute.ModAttributes;
import com.tearhpi.immortal.profession.ProfessionActive;
import com.tearhpi.immortal.enemy.EnemyDefinition;
import com.tearhpi.immortal.enemy.EnemyRank;
import com.tearhpi.immortal.enemy.EnemyRegistry;
import com.tearhpi.immortal.profession.Profession;
import com.tearhpi.immortal.profession.ProfessionService;
import com.tearhpi.immortal.profession.Talent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 实机自检：只带 -Dvangogh.selftest=true 时运行。 */
@Mod.EventBusSubscriber(modid = VangoghDLC.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VgSelfTest {

    private static final boolean ENABLED = Boolean.getBoolean("vangogh.selftest");
    private static int tick;
    private static boolean done;
    private static Mob dummy;

    private VgSelfTest() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (!ENABLED || done || event.phase != TickEvent.Phase.END) {
            return;
        }
        if (event.getServer() == null) {
            return;
        }
        ServerPlayer player = event.getServer().m_6846_().m_11314_().stream().findFirst().orElse(null);
        if (player == null) {
            return;
        }
        ++tick;
        if (tick < 80) {
            return;
        }
        done = true;
        try {
            run(player);
        } catch (Throwable t) {
            VangoghDLC.LOGGER.error("[Selftest] 异常", t);
        }
        VangoghDLC.LOGGER.info("[Selftest] DONE");
    }

    private static void run(ServerPlayer player) {
        Profession p = VgProf.PROFESSION;
        boolean contains = false;
        StringBuilder names = new StringBuilder();
        for (Profession value : Profession.values()) {
            names.append(value.name()).append(',');
            if (value == p) {
                contains = true;
            }
        }
        VangoghDLC.LOGGER.info("[Selftest] 职业表完整={} ordinal={} 列表={}",
                contains, p == null ? -1 : p.ordinal(), names);

        boolean chosen = ProfessionService.choose(player, p);
        if (!chosen) {
            ProfessionService.data(player).m_128405_("Profession", p.ordinal());
            ProfessionService.sync(player);
        }
        VangoghDLC.LOGGER.info("[Selftest] 选择职业={} 当前={} title={} supported={} skill={} cd={}s",
                chosen, ProfessionService.profession(player), ProfessionActive.title(p),
                ProfessionActive.supported(p), ProfessionActive.title(p),
                ProfessionActive.cooldownSeconds(p, ProfessionActive.upgrades(player)));

        for (Talent talent : new Talent[]{VgTalents.STAR_CHORUS, VgTalents.STARRY_RIVER, VgTalents.SUNFLOWER,
                VgTalents.SELF_PORTRAIT, VgTalents.CROWS, VgTalents.BEDROOM, VgTalents.ABSINTHE,
                VgTalents.IRISES, VgTalents.CYPRESS, VgTalents.RHONE, VgTalents.CAFE,
                VgTalents.IMPASTO_KNIFE, VgTalents.POINTILLISM, VgTalents.GOLDEN_WHEAT}) {
            boolean ok = ProfessionService.grantTalent(player, talent);
            VangoghDLC.LOGGER.info("[Selftest] 授予天赋 {} ok={} has={}",
                    talent.id(), ok, VgTalents.has(player, talent));
        }

        VgProf.setPigment(player, 80);
        VangoghDLC.LOGGER.info("[Selftest] 颜料={} 上限={} 黄调={}",
                VgProf.pigment(player), VgProf.pigmentMax(player), VgProf.yellow(player));

        int maxMana = (int) Math.max(1.0,
                player.m_21133_(ModAttributes.IMMORTAL_PLAYER_MAGIC_POINT_MAX.get()));
        com.tearhpi.immortal.entity.capability.PlayerMana.setManaInServer(maxMana, maxMana, player);
        ProfessionService.data(player).m_128356_(com.immortaldlc.core.SkillRuntime
                .readyKey(VgProf.DLC), 0L);
        boolean cast = ProfessionActive.cast(player);
        VangoghDLC.LOGGER.info("[Selftest] 施法={} 领域={} 颜料(施放后)={} 剩余={}t",
                cast, VgDomain.active().size(), VgProf.pigment(player),
                Math.max(0L, ProfessionActive.remaining(player)));

        spawnDummy(player);
        if (dummy != null) {
            DlcBuffs.apply(dummy, VgBuffs.PAINT, 10.0, 8);
            VangoghDLC.LOGGER.info("[Selftest] 假人色斑={} hp={}", VgDomain.markOf(dummy), dummy.m_21223_());
            float before = dummy.m_21223_();
            VgProf.setPigment(player, 0);
            boolean boom = VgPassive.detonate(player, dummy);
            VangoghDLC.LOGGER.info("[Selftest] 引爆={} 伤害={} hp {}->{} 颜料={}",
                    boom, before - dummy.m_21223_(), before, dummy.m_21223_(), VgProf.pigment(player));
            DlcEffects.addShield(player, 20);
            VgStacks.addGalaxy(player, 3);
            VgStacks.addWarmth(player, 2);
            DlcStats.set(player, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(),
                    "selftest_light", 0.5, AttributeModifier.Operation.MULTIPLY_TOTAL);
            VangoghDLC.LOGGER.info("[Selftest] buff 星河={} 暖意={} 护盾={}",
                    VgStacks.galaxy(player),
                    VgStacks.warmth(player),
                    DlcEffects.shield(player));
        }
        // -Dvangogh.selftest.keep=true 时保留领域，便于验证 tick 内的持续效果
        if (!Boolean.getBoolean("vangogh.selftest.keep")) {
            VgDomain.abort(player);
        }
    }

    private static void spawnDummy(ServerPlayer player) {
        try {
            EnemyDefinition def = null;
            for (EnemyDefinition candidate : EnemyRegistry.all()) {
                if (candidate.rank() == EnemyRank.NORMAL && candidate.id() > 0) {
                    def = candidate;
                    break;
                }
            }
            if (def == null) {
                return;
            }
            net.minecraft.world.phys.Vec3 pos = new net.minecraft.world.phys.Vec3(
                    player.m_20185_() + 2.0, player.m_20186_(), player.m_20189_());
            Mob mob = EnemyRegistry.spawn(player.m_284548_(), def.id(), pos);
            if (mob == null) {
                return;
            }
            DlcStats.set(mob, ModAttributes.IMMORTAL_MAX_HEALTH.get(), "selftest_hp",
                    1000000.0, AttributeModifier.Operation.ADDITION);
            mob.m_21153_(mob.m_21233_());
            dummy = mob;
        } catch (Throwable t) {
            VangoghDLC.LOGGER.warn("[Selftest] 召敌失败", t);
        }
    }
}
