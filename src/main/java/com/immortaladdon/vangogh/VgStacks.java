package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcStats;
import com.tearhpi.immortal.attribute.ModAttributes;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * 「暖意 / 星河」层数：不再用 MobEffect，改为自管状态 + 属性修饰符，
 * 因此不会出现在原生 buff 列表里，只由 VgHud 在左下角显示。
 */
public final class VgStacks {

    private static final UUID WARMTH_ID = UUID.fromString("9c5b1f3e-0d0a-4b7c-9a3e-1f2d3c4b5a01");
    private static final int WARMTH_MAX = 4;
    private static final double WARMTH_PER = -0.04;      // 每层 −4% 受到伤害

    private static final UUID GALAXY_L_ID = UUID.fromString("9c5b1f3e-0d0a-4b7c-9a3e-1f2d3c4b5a02");
    private static final UUID GALAXY_D_ID = UUID.fromString("9c5b1f3e-0d0a-4b7c-9a3e-1f2d3c4b5a03");
    private static final int GALAXY_MAX = 6;
    private static final double GALAXY_PER = 0.03;       // 每层 +3% 光/暗伤害
    private static final long GALAXY_LIFE = 240L;        // 12s
    private static final UUID DIRECT_GALAXY_SOURCE = UUID.fromString("9c5b1f3e-0d0a-4b7c-9a3e-1f2d3c4b5a04");

    private static final class Galaxy {
        int level;
        long end;
    }

    private static final class State {
        int warmth;
        long crowsEnd;
        long detonateReady;
        final Map<UUID, Galaxy> galaxy = new HashMap<>();
    }

    private static final Map<MinecraftServer, Map<UUID, State>> SERVERS = new ConcurrentHashMap<>();

    private VgStacks() {
    }

    private static State state(ServerPlayer player) {
        return SERVERS.computeIfAbsent(player.m_20194_(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(player.m_20148_(), k -> new State());
    }

    private static State find(ServerPlayer player) {
        Map<UUID, State> states = SERVERS.get(player.m_20194_());
        return states == null ? null : states.get(player.m_20148_());
    }

    public static int warmth(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) return 0;
        State s = find(player);
        return s == null ? 0 : s.warmth;
    }

    public static int galaxy(ServerPlayer player) {
        if (!VgOrderGuard.eventsEnabled()) return 0;
        State s = find(player);
        if (s == null) return 0;
        long now = player.m_9236_().m_46467_();
        int total = 0;
        for (Galaxy source : s.galaxy.values()) {
            if (now < source.end) total += source.level;
        }
        return Math.min(GALAXY_MAX, total);
    }

    /** 暖意 +1（上限 4）。 */
    public static int addWarmth(ServerPlayer player, int add) {
        if (!VgOrderGuard.talentsEnabled()) return 0;
        State s = state(player);
        s.warmth = Math.min(WARMTH_MAX, s.warmth + Math.max(1, add));
        apply(player);
        VgNetwork.sync(player);
        return s.warmth;
    }

    /** 群鸦击杀奖励：固定 +15% 移速，重复击杀只刷新 5 秒时长。 */
    static void grantCrows(ServerPlayer player) {
        if (!VgOrderGuard.talentsEnabled()) return;
        state(player).crowsEnd = player.m_9236_().m_46467_() + 100L;
        apply(player);
    }

    static boolean beginDetonationCooldown(ServerPlayer player, int ticks) {
        State s = state(player);
        long now = player.m_20194_().m_129921_();
        if (now < s.detonateReady) return false;
        s.detonateReady = now + ticks;
        return true;
    }

    /** 星河 +1（上限 6），每次刷新 12s。 */
    public static int addGalaxy(ServerPlayer player, int add) {
        return addGalaxy(player, DIRECT_GALAXY_SOURCE, add);
    }

    /** 每个领域独立累积与计时，聚合层数最多 6 层。 */
    static int addGalaxy(ServerPlayer player, UUID source, int add) {
        if (!VgOrderGuard.eventsEnabled()) return 0;
        State s = state(player);
        Galaxy g = s.galaxy.computeIfAbsent(source, k -> new Galaxy());
        long now = player.m_9236_().m_46467_();
        g.level = Math.min(GALAXY_MAX, (now < g.end ? g.level : 0) + Math.max(1, add));
        g.end = now + GALAXY_LIFE;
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

    /** 只移除结束领域贡献的星河，包含已离开该领域的玩家。 */
    static void clearGalaxySource(MinecraftServer server, UUID source) {
        Map<UUID, State> states = SERVERS.get(server);
        if (states == null) return;
        for (Map.Entry<UUID, State> entry : states.entrySet()) {
            if (entry.getValue().galaxy.remove(source) == null) continue;
            ServerPlayer player = StarryVfxNetwork.find(server, entry.getKey());
            if (player != null) {
                apply(player);
                VgNetwork.sync(player);
            }
        }
    }

    /** Called on a switch transition, also covering offline contributors and recipients. */
    static void suspend(MinecraftServer server, boolean eventsEnabled, boolean talentsEnabled) {
        Map<UUID, State> states = SERVERS.get(server);
        if (states == null) return;
        for (State state : states.values()) {
            if (!eventsEnabled) state.galaxy.clear();
            if (!talentsEnabled) state.crowsEnd = 0L;
        }
    }

    /** run-end / 服务器停止时清空在线属性和全部离线缓存。 */
    static void clear(MinecraftServer server) {
        SERVERS.remove(server);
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

    /** 每秒（或更频繁）检查星河是否过期。 */
    public static void tick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            State s = find(player);
            if (s == null) {
                continue;
            }
            long now = player.m_9236_().m_46467_();
            if (s.crowsEnd != 0L && now >= s.crowsEnd) {
                s.crowsEnd = 0L;
                apply(player);
            }
            if (s.galaxy.values().removeIf(g -> now >= g.end)) {
                apply(player);
                VgNetwork.sync(player);
            }
        }
    }

    /** 把层数写进属性；层数为 0 时移除修饰符。 */
    private static void apply(ServerPlayer player) {
        State s = find(player);
        int w = warmth(player);
        int g = galaxy(player);
        DlcStats.set(player, net.minecraft.world.entity.ai.attributes.Attributes.f_22279_, "vg_crows_speed",
                s != null && VgOrderGuard.talentsEnabled() && player.m_9236_().m_46467_() < s.crowsEnd ? 0.15 : 0.0,
                AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(player, ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION.get(), WARMTH_ID, "vangogh:warmth",
                w * WARMTH_PER, AttributeModifier.Operation.ADDITION);
        set(player, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), GALAXY_L_ID, "vangogh:galaxy_light",
                g * GALAXY_PER, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(player, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), GALAXY_D_ID, "vangogh:galaxy_dark",
                g * GALAXY_PER, AttributeModifier.Operation.MULTIPLY_TOTAL);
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
        inst.m_22120_(id);                     // 先按 UUID 移除旧修饰符
        if (Math.abs(amount) > 1e-9) {
            inst.m_22118_(new AttributeModifier(id, name, amount, op));
        }
    }
}
