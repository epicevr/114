package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcRegistrar;
import com.immortaldlc.core.DlcBuffs;
import com.immortaldlc.core.DlcEffects;
import com.immortaldlc.core.DlcPlayerData;
import com.immortaldlc.core.DlcStats;
import com.tearhpi.immortal.attribute.ModAttributes;
import com.tearhpi.immortal.combat.DamageContext;
import com.tearhpi.immortal.profession.ProfessionCombat;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/** 事件汇总：tick、天赋触发、击杀、节点。 */
@Mod.EventBusSubscriber(modid = VangoghDLC.MODID)
public final class VgEvents {

    private VgEvents() {
    }

    public static void attach(DlcRegistrar r) {
        VgPassive.attach(r);
        r.tick(VgEvents::onTick);
        r.stats(VgStats::refresh);
        r.onKill(VgEvents::onKill);
        r.onEntityHeal(VgEvents::onHeal);
        r.onEntityDamagedPre(VgEvents::onDamagedPre);
        r.onRoomStart(VgEvents::onRoomStart);
        r.onBattleWon(VgEvents::onBattleWon);
        r.onNodeStart(VgEvents::onNodeStart);
    }

    public static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> VangoghDLC.LOGGER.info(
                "[Vangogh] 星夜画师已就绪：{}", VgProf.PROFESSION));
    }

    // ---------------------------------------------------------------- tick

    private static void onTick(ServerPlayer p) {
        try {
            VgDomain.tick(p);
            long now = p.m_9236_().m_46467_();
            if (now % 20L == 0L) {
                int pigment = VgProf.pigment(p);
                if (pigment > 0) {
                    VgProf.addPigment(p, -1);
                }
                VgNetwork.sync(p);
            }
            selfPortrait(p);
        } catch (Throwable t) {
            VangoghDLC.LOGGER.warn("[Vangogh] tick 异常", t);
        }
    }

    private static void selfPortrait(ServerPlayer p) {
        if (!VgProf.is(p) || !VgTalents.has(p, VgTalents.SELF_PORTRAIT)) {
            return;
        }
        if (DlcPlayerData.flag(p, "vg_self_portrait")) {
            return;
        }
        if (p.m_21223_() > 0.0f && p.m_21223_() < p.m_21233_() * 0.4f) {
            DlcPlayerData.setFlag(p, "vg_self_portrait", true);
            VgProf.addPigment(p, 60);
            DlcBuffs.apply(p, VgBuffs.SELF_PORTRAIT, 8.0, 1);
            PaintVfxNetwork.portrait(p);
            DlcEffects.addShield(p, (int) Math.max(1.0, p.m_21233_() * 0.2));
            DlcStats.set(p, ModAttributes.IMMORTAL_MAX_HEALTH.get(), "vg_self_cost",
                    -0.10, AttributeModifier.Operation.MULTIPLY_TOTAL);
            p.m_5661_(net.minecraft.network.chat.Component.m_237113_(
                    "§6自画像·1889：以生命换一笔重涂。"), true);
        }
    }

    // ---------------------------------------------------------------- hooks

    private static void onKill(ServerPlayer player, LivingEntity victim) {
        if (!(victim instanceof Mob mob) || !VgTalents.has(player, VgTalents.CROWS)) {
            return;
        }
        for (LivingEntity other : mob.m_9236_().m_45976_(Mob.class, mob.m_20191_().m_82400_(4.0))) {
            if (other instanceof Mob m && m != mob && ProfessionCombat.enemy(m)) {
                DlcBuffs.apply(m, VgBuffs.PAINT, 10.0, 2);
                PaintVfxNetwork.mark(player, m);
            }
        }
    }

    private static float onHeal(LivingEntity entity, float amount) {
        if (entity instanceof ServerPlayer p && VgTalents.has(p, VgTalents.ABSINTHE)) {
            return amount * 1.25f;
        }
        return amount;
    }

    private static void onDamagedPre(LivingEntity entity, DamageContext ctx) {
        if (!(entity instanceof Mob mob) || !(ctx.getAttacker() instanceof ServerPlayer player)) {
            return;
        }
        if (!VgTalents.has(player, VgTalents.CROWS)) {
            return;
        }
        if (mob.m_21223_() < mob.m_21233_() * 0.3) {
            ctx.multiplyFinalDamage("vangogh:crows", 1.20);
        }
    }

    private static void onRoomStart(ServerPlayer player, int roomId, int area) {
        if (!VgTalents.has(player, VgTalents.BEDROOM) || DlcPlayerData.flag(player, "vg_bedroom")) {
            return;
        }
        DlcPlayerData.setFlag(player, "vg_bedroom", true);
        DlcEffects.addShield(player, (int) Math.max(1.0, player.m_21233_() * 0.2));
    }

    private static void onBattleWon(ServerPlayer player) {
        DlcPlayerData.setFlag(player, "vg_bedroom", false);
        DlcPlayerData.setFlag(player, "vg_self_portrait", false);
    }

    private static void onNodeStart(ServerPlayer player) {
        if (!VgTalents.has(player, VgTalents.IRISES)) {
            return;
        }
        int count = DlcPlayerData.number(player, "vg_iris");
        if (count >= 5) {
            return;
        }
        applyIris(player, count, ThreadLocalRandom.current().nextInt(5));
        DlcPlayerData.setNumber(player, "vg_iris", count + 1);
    }

    private static void applyIris(ServerPlayer p, int index, int roll) {
        String key = "vg_iris_" + index;
        switch (roll) {
            case 0 -> DlcStats.set(p, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), key, 0.04,
                    AttributeModifier.Operation.MULTIPLY_TOTAL);
            case 1 -> DlcStats.set(p, ModAttributes.IMMORTAL_MAX_HEALTH.get(), key, 0.05,
                    AttributeModifier.Operation.MULTIPLY_TOTAL);
            case 2 -> DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_CRITICAL_CHANCE.get(), key, 3.0,
                    AttributeModifier.Operation.ADDITION);
            case 3 -> DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION.get(), key, -0.03,
                    AttributeModifier.Operation.MULTIPLY_TOTAL);
            default -> DlcStats.set(p, Attributes.f_22279_, key, 0.03,
                    AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
    }

    /** 供节点 Mixin 调用。 */
    public static void onShopNode(ServerPlayer player) {
        if (!VgTalents.has(player, VgTalents.CAFE)) {
            return;
        }
        try {
            if (player.m_20194_() != null) {
                com.tearhpi.immortal.coin.CoinService.add(player.m_20194_(), 60L);
            }
        } catch (Throwable ignored) {
        }
        // 暖意：可叠加（最多 4 层），每层 30 分钟；叠层才是重点，不再用离谱的长时长。
        // 界面上不显示原生 buff 图标（effect 设了 invisible），改由 VgHud 在颜料面板上方显示层数。
        DlcBuffs.apply(player, VgBuffs.WARMTH, 1800.0,
                Math.min(VgBuffs.WARMTH.maxLevel(), DlcBuffs.level(player, VgBuffs.WARMTH) + 1));
        PaintVfxNetwork.cafe(player);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            VgDomain.tickVfx(event.getServer());
            PaintVfxNetwork.tick(event.getServer());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            VgDomain.abortBlue(player);
            PaintVfxNetwork.playerLeft(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            VgDomain.abortBlue(player);
            VgDomain.observerLeft(player);
            PaintVfxNetwork.playerLeft(player);
        }
    }

    @SubscribeEvent
    public static void onDimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            VgDomain.abortBlue(player);
            VgDomain.observerLeft(player);
            PaintVfxNetwork.playerLeft(player);
        }
    }

    @SubscribeEvent
    public static void clearOnServerStop(ServerStoppingEvent event) {
        VgDomain.clear(event.getServer());
        PaintVfxNetwork.clear(event.getServer());
    }
}
