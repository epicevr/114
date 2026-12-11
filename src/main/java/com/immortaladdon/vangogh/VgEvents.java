package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcRegistrar;
import com.immortaldlc.core.DlcBuffs;
import com.immortaldlc.core.DlcEffects;
import com.immortaldlc.core.DlcPlayerData;
import com.tearhpi.immortal.attribute.ModAttributes;
import com.tearhpi.immortal.combat.DamageContext;
import com.tearhpi.immortal.combat.DamageElement;
import com.tearhpi.immortal.enemy.EnemyRegistry;
import com.tearhpi.immortal.summon.SummonEntity;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/** 事件汇总：tick、双色共鸣、Boss 颜料侵蚀、14 条天赋触发、吸收护盾、击杀与节点。 */
@Mod.EventBusSubscriber(modid = VangoghDLC.MODID)
public final class VgEvents {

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

    /** 给予按最大生命比例封顶的伤害吸收护盾（原生 absorption 槽，与核心结算无缝衔接）。 */
    static void addAbsorptionShield(ServerPlayer player, double amount, double capRatio) {
        if (player == null || amount <= 0.0 || !player.m_6084_()) {
            return;
        }
        float maxHp = player.m_21233_();
        float cap = (float) Math.max(1.0, maxHp * Math.max(0.05, capRatio));
        float current = player.m_6103_();
        float next = (float) Math.min(cap, current + amount);
        if (next > current) {
            player.m_7911_(next);
        }
    }

    /** 治疗玩家，并将过量治疗的 50% 转化为伤害吸收护盾。 */
    static void healWithOverhealShield(ServerPlayer player, double healAmount, double shieldCapRatio) {
        if (player == null || healAmount <= 0.0 || !player.m_6084_()) {
            return;
        }
        double missing = Math.max(0.0, player.m_21233_() - player.m_21223_());
        DlcEffects.heal(player, healAmount);
        double overheal = Math.max(0.0, healAmount - missing);
        if (overheal > 0.0) {
            addAbsorptionShield(player, overheal * VgBalance.OVERHEAL_TO_ABSORPTION, shieldCapRatio);
        }
    }

    // ---------------------------------------------------------------- tick

    private static void onTick(ServerPlayer p) {
        if (!VgOrderGuard.eventsEnabled()) {
            return;
        }
        try {
            VgDomain.tick(p);
            long now = p.m_9236_().m_46467_();
            if (now % 20L == 0L) {
                // 战斗中不衰减；仅脱战 5 秒后且未锁光时缓慢风干 -2/s
                int pigment = VgProf.pigment(p);
                if (pigment > 0 && !VgStacks.inCombat(p) && !VgDomain.isYellowLocked(p)) {
                    VgProf.addPigment(p, -VgBalance.PIGMENT_OUT_OF_COMBAT_DECAY);
                }
                if (VgTalents.has(p, VgTalents.BEDROOM) && VgStacks.checkBedroomIdleRefresh(p)) {
                    addAbsorptionShield(p, p.m_21233_() * VgBalance.BEDROOM_REFRESH_SHIELD,
                            VgBalance.BEDROOM_START_SHIELD);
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
        if (p.m_21223_() > 0.0f && p.m_21223_() < p.m_21233_() * VgBalance.PORTRAIT_LOW_HP_THRESHOLD) {
            if (!VgStacks.tryTriggerPortraitMajor(p)) {
                return;
            }
            VgProf.addPigment(p, 60);
            DlcBuffs.apply(p, VgBuffs.SELF_PORTRAIT, VgBalance.PORTRAIT_MAJOR_DURATION_SEC, 1);
            PaintVfxNetwork.portrait(p);
            addAbsorptionShield(p, p.m_21233_() * VgBalance.PORTRAIT_MAJOR_SHIELD,
                    Math.max(VgBalance.ABSORPTION_CAP_RATIO, VgBalance.PORTRAIT_MAJOR_SHIELD));
            p.m_5661_(Component.m_237113_("§6自画像·1889：最后一笔，落在最亮的颜色上。"), true);
        }
    }

    // ---------------------------------------------------------------- hooks

    private static void onKill(ServerPlayer player, LivingEntity victim) {
        if (!(victim instanceof Mob mob) || victim instanceof SummonEntity || EnemyRegistry.of(mob) == null) {
            return;
        }
        VgStacks.markCombat(player);
        if (VgProf.active(player)) {
            VgProf.addPigment(player, VgBalance.PIGMENT_GAIN_KILL);
        }
        // 麦田群鸦（纯通用，不再泄露画师色斑）：击杀后 6s 移速/攻速/攻击 +20%
        if (VgTalents.has(player, VgTalents.CROWS)) {
            VgStacks.grantCrows(player);
        }
        // 阿尔勒的卧室：每击杀 3 名敌人补 10% 最大生命护盾
        if (VgTalents.has(player, VgTalents.BEDROOM) && VgStacks.recordBedroomKill(player)) {
            addAbsorptionShield(player, player.m_21233_() * VgBalance.BEDROOM_REFRESH_SHIELD,
                    VgBalance.BEDROOM_START_SHIELD);
        }
    }

    private static float onHeal(LivingEntity entity, float amount) {
        if (entity instanceof ServerPlayer p && amount > 0.0f && VgTalents.has(p, VgTalents.ABSINTHE)) {
            float boosted = (float) (amount * VgBalance.ABSINTHE_HEAL_MULT);
            double missing = Math.max(0.0, p.m_21233_() - p.m_21223_());
            double overheal = Math.max(0.0, boosted - missing);
            if (overheal > 0.0) {
                addAbsorptionShield(p, overheal * VgBalance.OVERHEAL_TO_ABSORPTION, VgBalance.ABSINTHE_ABSORB_CAP);
            }
            VgStacks.grantAbsintheAttack(p);
            return boosted;
        }
        return amount;
    }

    private static void onDamagedPre(LivingEntity entity, DamageContext ctx) {
        if (entity instanceof ServerPlayer victim) {
            VgStacks.recordPlayerHurt(victim);
            return;
        }
        if (!(entity instanceof Mob mob) || !(ctx.getAttacker() instanceof ServerPlayer player)) {
            return;
        }
        VgStacks.markCombat(player);

        // 双色共鸣：星夜画师无属性近战转当前色调元素，光/暗伤害统一取两者最高元素倍率
        if (VgProf.active(player)) {
            if (ctx.isMelee() && ctx.getElement() == DamageElement.PHYSICAL) {
                ctx.convertElement(VgProf.yellow(player) ? DamageElement.LIGHT : DamageElement.DARKNESS);
            }
            DamageElement el = ctx.getElement();
            if (el == DamageElement.LIGHT || el == DamageElement.DARKNESS) {
                double light = player.m_21133_(ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get());
                double dark = player.m_21133_(ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get());
                ctx.setElementMultiplier(Math.max(light, dark));
            }
        }

        // 涂抹（Boss 颜料侵蚀）：每层无视 2% 防御，且受引爆与技能伤害 +8%（满 +64%）
        if (VgOrderGuard.eventsEnabled()) {
            int bossSmear = VgEnemyMarks.bossSmearLevel(mob);
            if (bossSmear > 0) {
                ctx.multiplyRemainingDefense(1.0 - bossSmear * VgBalance.SMEAR_BOSS_DEF_SHRED_PER);
                if (!ctx.isMelee() || VgPassive.inInternalDamage()) {
                    ctx.multiplyFinalDamage("vangogh:smear_boss",
                            1.0 + bossSmear * VgBalance.SMEAR_BOSS_SKILL_VULN_PER);
                }
            }
        }

        // 向日葵专属：每 10 点当前颜料 +2.5% 最终伤害（向日葵领域锁光期间按满颜料计算）
        if (VgProf.active(player) && VgTalents.has(player, VgTalents.SUNFLOWER)) {
            double sunMult = VgBalance.sunflowerPigmentMultiplier(
                    VgProf.pigment(player), VgProf.pigmentMax(player), VgDomain.isYellowLocked(player));
            if (sunMult > 1.0) {
                ctx.multiplyFinalDamage("vangogh:sunflower_pigment", sunMult);
            }
        }

        // 自画像·1889（大自画像对非内部主动技能也生效必暴与翻倍）
        if (VgProf.active(player) && VgTalents.has(player, VgTalents.SELF_PORTRAIT)
                && DlcBuffs.has(player, VgBuffs.SELF_PORTRAIT)
                && !ctx.isMelee() && !VgPassive.inInternalDamage()) {
            ctx.setNonAttackCriticalStats(100.0, Double.NaN);
            ctx.setCriticalHit(true);
            ctx.multiplyFinalDamage("vangogh:self_portrait_skill", VgBalance.PORTRAIT_MAJOR_MULT);
        }

        // 麦田群鸦：对生命 <45% 目标最终伤害 +35%
        if (VgTalents.has(player, VgTalents.CROWS) && mob.m_21223_() < mob.m_21233_() * VgBalance.CROWS_LOW_HP) {
            ctx.multiplyFinalDamage("vangogh:crows", VgBalance.CROWS_EXEC_MULT);
        }

        // 阿尔勒的卧室：拥有护盾期间最终伤害 +20%
        if (VgTalents.has(player, VgTalents.BEDROOM) && VgStats.hasAnyShield(player)) {
            ctx.multiplyFinalDamage("vangogh:bedroom", VgBalance.BEDROOM_SHIELD_DMG_MULT);
        }

        // 柏树：生命 <60% 时最终伤害 +25%
        if (VgTalents.has(player, VgTalents.CYPRESS)
                && player.m_21223_() < player.m_21233_() * VgBalance.CYPRESS_LOW_HP) {
            ctx.multiplyFinalDamage("vangogh:cypress", VgBalance.CYPRESS_LOW_DMG_MULT);
        }

        // 夜间露天咖啡座（暖意）：每层最终伤害 +6%（满 5 层 +30%）
        int warmth = VgStacks.warmth(player);
        if (warmth > 0) {
            ctx.multiplyFinalDamage("vangogh:warmth", 1.0 + warmth * VgBalance.WARMTH_DMG_PER);
        }

        // 厚涂刀法：近战最终伤害 +20%
        if (VgTalents.has(player, VgTalents.IMPASTO_KNIFE) && ctx.isMelee()) {
            ctx.multiplyFinalDamage("vangogh:impasto_knife", VgBalance.KNIFE_MELEE_MULT);
        }

        // 金黄麦浪：常驻无视 20% 防御；非内部技能消耗暴击充能层数（最多 +60%）
        if (VgTalents.has(player, VgTalents.GOLDEN_WHEAT)) {
            ctx.multiplyRemainingDefense(1.0 - VgBalance.WHEAT_IGNORE_DEF);
            if (!ctx.isMelee() && !VgPassive.inInternalDamage()) {
                int wheat = VgStacks.consumeWheatStacks(player);
                if (wheat > 0) {
                    ctx.multiplyFinalDamage("vangogh:golden_wheat", 1.0 + wheat * VgBalance.WHEAT_SKILL_BONUS_PER);
                }
            }
        }

        // 群星共绘（团队天赋）：队友攻击带色斑/干裂画布敌人 +25%；领域内全队 +15%
        if (VgTalents.teamHasChorus(player)) {
            if (!VgProf.is(player) && VgEnemyMarks.isMarked(mob)) {
                ctx.multiplyFinalDamage("vangogh:star_chorus_mark", VgBalance.CHORUS_MARKED_DAMAGE);
            }
            if (VgDomain.inChorusDomain(player)) {
                ctx.multiplyFinalDamage("vangogh:star_chorus_domain", VgBalance.CHORUS_DOMAIN_DAMAGE);
            }
        }
    }

    private static void onRoomStart(ServerPlayer player, int roomId, int area) {
        if (VgProf.active(player)) {
            VgProf.addPigment(player, VgBalance.PIGMENT_GAIN_ROOM_START);
            VgStacks.markCombat(player);
        }
        if (!VgTalents.has(player, VgTalents.BEDROOM) || DlcPlayerData.flag(player, "vg_bedroom")) {
            return;
        }
        DlcPlayerData.setFlag(player, "vg_bedroom", true);
        addAbsorptionShield(player, player.m_21233_() * VgBalance.BEDROOM_START_SHIELD,
                VgBalance.BEDROOM_START_SHIELD);
    }

    private static void onBattleWon(ServerPlayer player) {
        DlcPlayerData.setFlag(player, "vg_bedroom", false);
        DlcPlayerData.setFlag(player, "vg_self_portrait", false);
        VgStacks.resetPortraitCooldown(player);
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
                com.tearhpi.immortal.coin.CoinService.add(player.m_20194_(), VgBalance.CAFE_COINS);
            }
        } catch (Throwable ignored) {
        }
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
        if (events == VgOrderGuard.eventsEnabled(previous) && talents == VgOrderGuard.talentsEnabled(previous)) {
            return;
        }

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
        if (current == 0) {
            APPLIED_SWITCHES.remove(server);
        } else {
            APPLIED_SWITCHES.put(server, current);
        }
    }

    private static void reconcilePlayer(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) {
            DlcBuffs.remove(player, VgBuffs.SELF_PORTRAIT);
        }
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
        if (event.getEntity() instanceof ServerPlayer player) {
            reconcilePlayer(player);
        }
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
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            VgIris.clearApplied(player);
        }
        PaintVfxNetwork.clear(server);
        APPLIED_SWITCHES.remove(server);
    }
}
