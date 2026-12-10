package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcRegistrar;
import com.immortaldlc.core.DlcBuffs;
import com.immortaldlc.core.DlcEffects;
import com.immortaldlc.core.DlcPlayerData;
import com.tearhpi.immortal.combat.DamageContext;
import com.tearhpi.immortal.enemy.EnemyRegistry;
import com.tearhpi.immortal.profession.ProfessionCombat;
import com.tearhpi.immortal.summon.SummonEntity;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/** 事件汇总：tick、天赋触发、击杀、节点。 */
@Mod.EventBusSubscriber(modid = VangoghDLC.MODID)
public final class VgEvents {

    // Tracks which transitions have been applied, never used as an alternate source of gameplay policy.
    private static final Map<MinecraftServer, Integer> APPLIED_SWITCHES = new ConcurrentHashMap<>();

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
        r.onNodeStart(VgIris::onNodeStart);
        r.onRunEnd(VgEvents::onRunEnd);
    }

    public static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> VangoghDLC.LOGGER.info(
                "[Vangogh] 星夜画师已就绪：{}", VgProf.PROFESSION));
    }

    // ---------------------------------------------------------------- tick

    private static void onTick(ServerPlayer p) {
        if (!VgOrderGuard.eventsEnabled()) return;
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
            p.m_5661_(net.minecraft.network.chat.Component.m_237113_(
                    "§6自画像·1889：最后一笔，落在最亮的颜色上。"), true);
        }
    }

    // ---------------------------------------------------------------- hooks

    private static void onKill(ServerPlayer player, LivingEntity victim) {
        // The framework dispatches kills after the victim has died.
        if (!(victim instanceof Mob mob) || !VgTalents.has(player, VgTalents.CROWS)
                || victim instanceof SummonEntity || EnemyRegistry.of(mob) == null) {
            return;
        }
        VgStacks.grantCrows(player);
        for (LivingEntity other : mob.m_9236_().m_45976_(Mob.class, mob.m_20191_().m_82400_(4.0))) {
            if (other instanceof Mob m && m != mob && ProfessionCombat.enemy(m)) {
                DlcBuffs.apply(m, VgBuffs.PAINT, 10.0, 2);
                VgEnemyMarks.refreshPaint(m);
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

    private static void onRunEnd(MinecraftServer server) {
        VgDomain.clear(server);
        VgStacks.clear(server);
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            VgIris.endRun(player);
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
        // 暖意：自管层数（不再是 MobEffect），左下角 HUD 显示，最多 4 层。
        VgStacks.addWarmth(player, 1);
        PaintVfxNetwork.cafe(player);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            MinecraftServer server = event.getServer();
            applySwitches(server);
            VgDomain.tickVfx(server);
            if (server.m_129921_() % 20L == 0L) {
                VgEnemyMarks.sweep();
            }
            VgStacks.tick(server);
            PaintVfxNetwork.tick(server);
        }
    }

    private static void applySwitches(MinecraftServer server) {
        int previous = APPLIED_SWITCHES.getOrDefault(server, 0);
        int current = VgOrderGuard.mask();
        boolean events = VgOrderGuard.eventsEnabled(current);
        boolean talents = VgOrderGuard.talentsEnabled(current);
        if (events == VgOrderGuard.eventsEnabled(previous) && talents == VgOrderGuard.talentsEnabled(previous)) return;

        if (!events && VgOrderGuard.eventsEnabled(previous)) {
            VgDomain.clear(server);
            VgEnemyMarks.clear(server);
            PaintVfxNetwork.suspend(server);
        }
        VgStacks.suspend(server, events, talents);
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            reconcilePlayer(player);
            VgStats.refresh(player);
        }
        if (current == 0) APPLIED_SWITCHES.remove(server);
        else APPLIED_SWITCHES.put(server, current);
    }

    private static void reconcilePlayer(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) DlcBuffs.remove(player, VgBuffs.SELF_PORTRAIT);
        VgIris.reconcile(player);
        VgStacks.reconcile(player);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            VgDomain.abort(player);
            PaintVfxNetwork.playerLeft(player);
        }
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof LivingEntity entity && !entity.m_9236_().m_5776_()) {
            MinecraftServer server = entity.m_20194_();
            // Initial chunks can load before DCR. Track their effects until the first server tick.
            int applied = server == null ? 0 : APPLIED_SWITCHES.getOrDefault(server, 0);
            VgEnemyMarks.onEntityLoaded(entity, VgOrderGuard.eventsEnabled(applied));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            reconcilePlayer(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) reconcilePlayer(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            VgDomain.abort(player);
            VgDomain.observerLeft(player);
            PaintVfxNetwork.playerLeft(player);
        }
    }

    @SubscribeEvent
    public static void onDimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            VgDomain.abort(player);
            VgDomain.observerLeft(player);
            PaintVfxNetwork.playerLeft(player);
        }
    }

    @SubscribeEvent
    public static void clearOnServerStop(ServerStoppingEvent event) {
        MinecraftServer server = event.getServer();
        VgDomain.clear(server);
        VgStacks.clear(server);
        for (ServerPlayer player : server.m_6846_().m_11314_()) VgIris.clearApplied(player);
        PaintVfxNetwork.clear(server);
        APPLIED_SWITCHES.remove(server);
    }
}
