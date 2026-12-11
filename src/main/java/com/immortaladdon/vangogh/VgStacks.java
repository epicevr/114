package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcStats;
import com.tearhpi.immortal.attribute.ModAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 玩家侧自管状态与层数（暖意 / 星河 / 色调迟滞 / 独立目标引爆冷却 / 延时连锁 / 天赋动态窗口）。
 * 暖意与星河不占用原生 MobEffect 栏，由 VgHud 在左下角显示。
 */
public final class VgStacks {

    private static final UUID WARMTH_ID = UUID.fromString("9c5b1f3e-0d0a-4b7c-9a3e-1f2d3c4b5a01");
    private static final UUID GALAXY_L_ID = UUID.fromString("9c5b1f3e-0d0a-4b7c-9a3e-1f2d3c4b5a02");
    private static final UUID GALAXY_D_ID = UUID.fromString("9c5b1f3e-0d0a-4b7c-9a3e-1f2d3c4b5a03");
    private static final UUID GALAXY_SKILL_ID = UUID.fromString("9c5b1f3e-0d0a-4b7c-9a3e-1f2d3c4b5a05");
    private static final UUID DIRECT_GALAXY_SOURCE = UUID.fromString("9c5b1f3e-0d0a-4b7c-9a3e-1f2d3c4b5a04");

    private static final class Galaxy {
        int level;
        long end;
    }

    private static final class PendingChain {
        final UUID playerId;
        final UUID mobId;
        final ServerLevel level;
        final long executeTick;
        final int chainDepth;

        PendingChain(UUID playerId, UUID mobId, ServerLevel level, long executeTick, int chainDepth) {
            this.playerId = playerId;
            this.mobId = mobId;
            this.level = level;
            this.executeTick = executeTick;
            this.chainDepth = chainDepth;
        }
    }

    private static final class State {
        int warmth;
        boolean yellowTone;
        long lastCombatTick;
        long crowsEnd;
        long absintheAtkEnd;
        long fervorEnd;
        long portraitMajorReady;
        int detonateCount;
        int wheatStacks;
        long nonMeleePigmentReady;
        long pointillismReady;
        long chorusCritReady;
        long knifeReadyTick;
        long knifeBuffEnd;
        long bedroomLastHurtTick;
        long bedroomNextRefreshTick;
        int bedroomKills;
        final Map<UUID, Long> targetDetonateReady = new HashMap<>();
        final Map<UUID, Long> nonMeleeMarkReady = new HashMap<>();
        final Map<UUID, Galaxy> galaxy = new HashMap<>();
    }

    private static final Map<MinecraftServer, Map<UUID, State>> SERVERS = new ConcurrentHashMap<>();
    private static final Map<MinecraftServer, List<PendingChain>> PENDING_CHAINS = new ConcurrentHashMap<>();

    private VgStacks() {
    }

    private static State state(ServerPlayer player) {
        return SERVERS.computeIfAbsent(player.m_20194_(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(player.m_20148_(), k -> new State());
    }

    private static State find(ServerPlayer player) {
        if (player == null || player.m_20194_() == null) {
            return null;
        }
        Map<UUID, State> states = SERVERS.get(player.m_20194_());
        return states == null ? null : states.get(player.m_20148_());
    }

    // ------------------------------------------------------------ 色调迟滞与战斗计时

    public static boolean isYellowTone(ServerPlayer player) {
        State s = find(player);
        return s != null && s.yellowTone;
    }

    /** 45/60 色调迟滞：≥60 进入光态，<45 回落暗态，45~59 保持原态。 */
    public static boolean updateTone(ServerPlayer player, int pigment) {
        State s = state(player);
        if (pigment >= VgBalance.PIGMENT_YELLOW_ENTER) {
            s.yellowTone = true;
        } else if (pigment < VgBalance.PIGMENT_YELLOW_EXIT) {
            s.yellowTone = false;
        }
        return s.yellowTone;
    }

    public static void markCombat(ServerPlayer player) {
        if (player == null || player.m_20194_() == null) {
            return;
        }
        state(player).lastCombatTick = player.m_9236_().m_46467_();
    }

    public static boolean inCombat(ServerPlayer player) {
        State s = find(player);
        if (s == null || s.lastCombatTick <= 0L) {
            return false;
        }
        long now = player.m_9236_().m_46467_();
        return now >= s.lastCombatTick && (now - s.lastCombatTick) <= VgBalance.PIGMENT_COMBAT_HOLD_TICKS;
    }

    // ------------------------------------------------------------ 独立目标引爆冷却与叠层冷却

    static boolean beginTargetDetonationCooldown(ServerPlayer player, UUID targetId, int ticks) {
        State s = state(player);
        long now = player.m_20194_().m_129921_();
        Long ready = s.targetDetonateReady.get(targetId);
        if (ready != null && now < ready) {
            return false;
        }
        s.targetDetonateReady.put(targetId, now + ticks);
        return true;
    }

    static boolean allowNonMeleeMark(ServerPlayer player, UUID targetId) {
        State s = state(player);
        long now = player.m_20194_().m_129921_();
        Long ready = s.nonMeleeMarkReady.get(targetId);
        if (ready != null && now < ready) {
            return false;
        }
        s.nonMeleeMarkReady.put(targetId, now + VgBalance.PIGMENT_NON_MELEE_CD_TICKS);
        return true;
    }

    static boolean allowNonMeleePigment(ServerPlayer player) {
        State s = state(player);
        long now = player.m_20194_().m_129921_();
        if (now < s.nonMeleePigmentReady) {
            return false;
        }
        s.nonMeleePigmentReady = now + VgBalance.PIGMENT_NON_MELEE_CD_TICKS;
        return true;
    }

    static boolean allowPointillismProc(ServerPlayer player) {
        State s = state(player);
        long now = player.m_20194_().m_129921_();
        if (now < s.pointillismReady) {
            return false;
        }
        s.pointillismReady = now + VgBalance.POINTILLISM_FOREIGN_CD_TICKS;
        return true;
    }

    static boolean allowChorusCrit(ServerPlayer player) {
        State s = state(player);
        long now = player.m_20194_().m_129921_();
        if (now < s.chorusCritReady) {
            return false;
        }
        s.chorusCritReady = now + VgBalance.CHORUS_CRIT_CD_TICKS;
        return true;
    }

    // ------------------------------------------------------------ 自画像灵感狂热 & 45s 冷却

    static boolean recordDetonationForFervor(ServerPlayer player) {
        State s = state(player);
        s.detonateCount++;
        if (s.detonateCount >= VgBalance.PORTRAIT_FERVOR_EVERY) {
            s.detonateCount = 0;
            s.fervorEnd = player.m_9236_().m_46467_() + VgBalance.PORTRAIT_FERVOR_TICKS;
            return true;
        }
        return false;
    }

    public static boolean inFervor(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) {
            return false;
        }
        State s = find(player);
        return s != null && player.m_9236_().m_46467_() < s.fervorEnd;
    }

    static boolean tryTriggerPortraitMajor(ServerPlayer player) {
        State s = state(player);
        long now = player.m_20194_().m_129921_();
        if (now < s.portraitMajorReady) {
            return false;
        }
        s.portraitMajorReady = now + VgBalance.PORTRAIT_MAJOR_CD_TICKS;
        return true;
    }

    static void resetPortraitCooldown(ServerPlayer player) {
        State s = find(player);
        if (s != null) {
            s.portraitMajorReady = 0L;
        }
    }

    // ------------------------------------------------------------ 金黄麦浪充能

    static void addWheatStack(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) {
            return;
        }
        State s = state(player);
        if (s.wheatStacks < VgBalance.WHEAT_MAX_STACKS) {
            s.wheatStacks++;
        }
    }

    static int consumeWheatStacks(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) {
            return 0;
        }
        State s = find(player);
        if (s == null || s.wheatStacks <= 0) {
            return 0;
        }
        int used = s.wheatStacks;
        s.wheatStacks = 0;
        return used;
    }

    public static int wheatStacks(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) {
            return 0;
        }
        State s = find(player);
        return s == null ? 0 : s.wheatStacks;
    }

    // ------------------------------------------------------------ 调色刀「破画一刀」

    static long paletteKnifeRemainingTicks(ServerPlayer player) {
        State s = find(player);
        if (s == null) {
            return 0L;
        }
        long now = player.m_20194_().m_129921_();
        return Math.max(0L, s.knifeReadyTick - now);
    }

    static boolean activatePaletteKnife(ServerPlayer player) {
        State s = state(player);
        long now = player.m_20194_().m_129921_();
        if (now < s.knifeReadyTick) {
            return false;
        }
        s.knifeReadyTick = now + VgBalance.PALETTE_KNIFE_CD_TICKS;
        s.knifeBuffEnd = player.m_9236_().m_46467_() + VgBalance.PALETTE_KNIFE_WINDOW_TICKS;
        return true;
    }

    static boolean consumePaletteKnifeStrike(ServerPlayer player) {
        if (!VgOrderGuard.eventsEnabled()) {
            return false;
        }
        State s = find(player);
        if (s == null || s.knifeBuffEnd <= 0L) {
            return false;
        }
        long now = player.m_9236_().m_46467_();
        if (now < s.knifeBuffEnd) {
            s.knifeBuffEnd = 0L;
            return true;
        }
        s.knifeBuffEnd = 0L;
        return false;
    }

    // ------------------------------------------------------------ 卧室 / 苦艾酒 / 群鸦动态状态

    static void recordPlayerHurt(ServerPlayer player) {
        State s = state(player);
        long now = player.m_9236_().m_46467_();
        s.lastCombatTick = now;
        s.bedroomLastHurtTick = now;
        s.bedroomNextRefreshTick = now + VgBalance.BEDROOM_REFRESH_TICKS;
    }

    static boolean checkBedroomIdleRefresh(ServerPlayer player) {
        State s = state(player);
        long now = player.m_9236_().m_46467_();
        if (s.bedroomNextRefreshTick <= 0L) {
            s.bedroomNextRefreshTick = now + VgBalance.BEDROOM_REFRESH_TICKS;
            return false;
        }
        if (now >= s.bedroomNextRefreshTick && (now - s.bedroomLastHurtTick) >= VgBalance.BEDROOM_REFRESH_TICKS) {
            s.bedroomNextRefreshTick = now + VgBalance.BEDROOM_REFRESH_TICKS;
            return true;
        }
        return false;
    }

    static boolean recordBedroomKill(ServerPlayer player) {
        State s = state(player);
        s.bedroomKills++;
        if (s.bedroomKills >= VgBalance.BEDROOM_KILL_REFRESH) {
            s.bedroomKills = 0;
            return true;
        }
        return false;
    }

    static void grantAbsintheAttack(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) {
            return;
        }
        state(player).absintheAtkEnd = player.m_9236_().m_46467_() + VgBalance.ABSINTHE_ATK_TICKS;
        apply(player);
    }

    static void grantCrows(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) {
            return;
        }
        state(player).crowsEnd = player.m_9236_().m_46467_() + VgBalance.CROWS_BUFF_TICKS;
        apply(player);
    }

    // ------------------------------------------------------------ 延时蓝调连锁引爆队列

    static void scheduleChainDetonation(ServerPlayer player, Mob target, int nextDepth) {
        MinecraftServer server = player.m_20194_();
        if (server == null || !(target.m_9236_() instanceof ServerLevel level)) {
            return;
        }
        List<PendingChain> list = PENDING_CHAINS.computeIfAbsent(server, k -> new ArrayList<>());
        synchronized (list) {
            if (list.size() >= 64) {
                return;
            }
            long exec = server.m_129921_() + VgBalance.DETONATE_CHAIN_DELAY_TICKS;
            list.add(new PendingChain(player.m_20148_(), target.m_20148_(), level, exec, nextDepth));
        }
    }

    // ------------------------------------------------------------ 暖意 / 星河

    public static int warmth(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) {
            return 0;
        }
        State s = find(player);
        return s == null ? 0 : s.warmth;
    }

    public static int galaxy(ServerPlayer player) {
        if (!VgOrderGuard.eventsEnabled()) {
            return 0;
        }
        State s = find(player);
        if (s == null) {
            return 0;
        }
        long now = player.m_9236_().m_46467_();
        int total = 0;
        for (Galaxy source : s.galaxy.values()) {
            if (now < source.end) {
                total += source.level;
            }
        }
        return Math.min(VgBalance.GALAXY_MAX, total);
    }

    /** 暖意 +1（上限 5）。 */
    public static int addWarmth(ServerPlayer player, int add) {
        if (!VgOrderGuard.talentsEnabled()) {
            return 0;
        }
        State s = state(player);
        s.warmth = Math.min(VgBalance.WARMTH_MAX, s.warmth + Math.max(1, add));
        apply(player);
        VgNetwork.sync(player);
        return s.warmth;
    }

    /** 星河 +1（上限 8），每次刷新 8s 余韵时长。 */
    public static int addGalaxy(ServerPlayer player, int add) {
        return addGalaxy(player, DIRECT_GALAXY_SOURCE, add);
    }

    /** 每个领域独立累积与计时，聚合层数最多 8 层。 */
    static int addGalaxy(ServerPlayer player, UUID source, int add) {
        if (!VgOrderGuard.eventsEnabled()) {
            return 0;
        }
        State s = state(player);
        Galaxy g = s.galaxy.computeIfAbsent(source, k -> new Galaxy());
        long now = player.m_9236_().m_46467_();
        g.level = Math.min(VgBalance.GALAXY_MAX, (now < g.end ? g.level : 0) + Math.max(1, add));
        g.end = now + VgBalance.GALAXY_AFTERGLOW_TICKS;
        apply(player);
        VgNetwork.sync(player);
        return galaxy(player);
    }

    public static void clearGalaxy(ServerPlayer player) {
        State s = find(player);
        if (s == null || s.galaxy.isEmpty()) {
            return;
        }
        s.galaxy.clear();
        apply(player);
        VgNetwork.sync(player);
    }

    /** 领域自然结束时：不瞬间清空，转为 8 秒余韵倒计时。 */
    static void releaseGalaxySource(MinecraftServer server, UUID source) {
        Map<UUID, State> states = SERVERS.get(server);
        if (states == null) {
            return;
        }
        for (Map.Entry<UUID, State> entry : states.entrySet()) {
            Galaxy g = entry.getValue().galaxy.get(source);
            if (g == null) {
                continue;
            }
            ServerPlayer player = StarryVfxNetwork.find(server, entry.getKey());
            if (player != null) {
                long now = player.m_9236_().m_46467_();
                if (now < g.end) {
                    g.end = Math.max(g.end, now + VgBalance.GALAXY_AFTERGLOW_TICKS);
                }
                apply(player);
                VgNetwork.sync(player);
            }
        }
    }

    /** 领域被强制中断或开关关闭时：立即清除该来源的星河。 */
    static void clearGalaxySource(MinecraftServer server, UUID source) {
        Map<UUID, State> states = SERVERS.get(server);
        if (states == null) {
            return;
        }
        for (Map.Entry<UUID, State> entry : states.entrySet()) {
            if (entry.getValue().galaxy.remove(source) == null) {
                continue;
            }
            ServerPlayer player = StarryVfxNetwork.find(server, entry.getKey());
            if (player != null) {
                apply(player);
                VgNetwork.sync(player);
            }
        }
    }

    /** Called on a switch transition, also covering offline contributors and recipients. */
    static void suspend(MinecraftServer server, boolean eventsEnabled, boolean talentsEnabled) {
        if (!eventsEnabled) {
            PENDING_CHAINS.remove(server);
        }
        Map<UUID, State> states = SERVERS.get(server);
        if (states == null) {
            return;
        }
        for (State state : states.values()) {
            if (!eventsEnabled) {
                state.galaxy.clear();
                state.knifeBuffEnd = 0L;
                state.targetDetonateReady.clear();
                state.nonMeleeMarkReady.clear();
            }
            if (!talentsEnabled) {
                state.crowsEnd = 0L;
                state.absintheAtkEnd = 0L;
                state.fervorEnd = 0L;
                state.wheatStacks = 0;
            }
        }
    }

    /** run-end / 服务器停止时清空在线属性和全部离线缓存。 */
    static void clear(MinecraftServer server) {
        SERVERS.remove(server);
        PENDING_CHAINS.remove(server);
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            apply(player);
            VgNetwork.sync(player);
        }
    }

    /** Reapply current run state or remove persisted modifiers left by a previous run. */
    static void reconcile(ServerPlayer player) {
        apply(player);
        VgNetwork.sync(player);
    }

    /** 每 tick 检查状态过期与延时连锁引爆。 */
    public static void tick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        tickPendingChains(server);
        long serverTick = server.m_129921_();
        boolean pruneMaps = (serverTick % 100L) == 0L;
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            State s = find(player);
            if (s == null) {
                continue;
            }
            long now = player.m_9236_().m_46467_();
            boolean changed = false;
            if (s.crowsEnd != 0L && now >= s.crowsEnd) {
                s.crowsEnd = 0L;
                changed = true;
            }
            if (s.absintheAtkEnd != 0L && now >= s.absintheAtkEnd) {
                s.absintheAtkEnd = 0L;
                changed = true;
            }
            if (s.galaxy.values().removeIf(g -> now >= g.end)) {
                changed = true;
                VgNetwork.sync(player);
            }
            if (pruneMaps) {
                s.targetDetonateReady.values().removeIf(ready -> serverTick >= ready);
                s.nonMeleeMarkReady.values().removeIf(ready -> serverTick >= ready);
            }
            if (changed) {
                apply(player);
            }
        }
    }

    private static void tickPendingChains(MinecraftServer server) {
        List<PendingChain> list = PENDING_CHAINS.get(server);
        if (list == null) {
            return;
        }
        long now = server.m_129921_();
        List<PendingChain> ready = null;
        synchronized (list) {
            if (list.isEmpty()) {
                return;
            }
            Iterator<PendingChain> it = list.iterator();
            while (it.hasNext()) {
                PendingChain c = it.next();
                if (now >= c.executeTick) {
                    if (ready == null) {
                        ready = new ArrayList<>();
                    }
                    ready.add(c);
                    it.remove();
                }
            }
        }
        if (ready == null || !VgOrderGuard.eventsEnabled()) {
            return;
        }
        for (PendingChain c : ready) {
            ServerPlayer player = server.m_6846_().m_11259_(c.playerId);
            if (player == null || !player.m_6084_() || !VgProf.active(player)) {
                continue;
            }
            Entity entity = c.level.m_8791_(c.mobId);
            if (entity instanceof Mob mob && mob.m_6084_() && mob.m_9236_() == player.m_9236_()) {
                if (VgDomain.markOf(mob) >= VgPassive.cap(player)) {
                    VgPassive.detonate(player, mob, 0, c.chainDepth, false, 1.0);
                }
            }
        }
    }

    /** 把动态层数写进属性；层数为 0 时移除修饰符。 */
    private static void apply(ServerPlayer player) {
        State s = find(player);
        int w = warmth(player);
        int g = galaxy(player);
        long now = player.m_9236_().m_46467_();
        boolean talentsOn = VgOrderGuard.talentsEnabled();
        boolean crowsActive = s != null && talentsOn && now < s.crowsEnd;
        boolean absintheAtk = s != null && talentsOn && now < s.absintheAtkEnd;

        DlcStats.set(player, Attributes.f_22279_, "vg_crows_speed",
                crowsActive ? VgBalance.CROWS_BUFF_SPEED : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        DlcStats.set(player, Attributes.f_22283_, "vg_crows_aspd",
                crowsActive ? VgBalance.CROWS_BUFF_ASPD : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        DlcStats.set(player, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), "vg_crows_atk",
                crowsActive ? VgBalance.CROWS_BUFF_ATK : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        DlcStats.set(player, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), "vg_absinthe_atk",
                absintheAtk ? VgBalance.ABSINTHE_ATK_BONUS : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

        set(player, ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION.get(), WARMTH_ID, "vangogh:warmth",
                w * VgBalance.WARMTH_PROT_PER, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(player, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), GALAXY_L_ID, "vangogh:galaxy_light",
                g * VgBalance.GALAXY_ELEMENT_PER, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(player, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), GALAXY_D_ID, "vangogh:galaxy_dark",
                g * VgBalance.GALAXY_ELEMENT_PER, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(player, ModAttributes.IMMORTAL_PLAYER_SKILL_DAMAGE_BONUS.get(), GALAXY_SKILL_ID, "vangogh:galaxy_skill",
                g * VgBalance.GALAXY_SKILL_PER, AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    private static void set(ServerPlayer player, Attribute attribute, UUID id, String name,
                            double amount, AttributeModifier.Operation op) {
        if (attribute == null) {
            return;
        }
        AttributeInstance inst = player.m_21051_(attribute);
        if (inst == null) {
            return;
        }
        inst.m_22120_(id);
        if (Math.abs(amount) > 1e-9) {
            inst.m_22118_(new AttributeModifier(id, name, amount, op));
        }
    }
}
