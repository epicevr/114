package com.immortaladdon.vangogh;

import com.tearhpi.immortal.attribute.ModAttributes;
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

    private static final class State {
        int warmth;
        int galaxy;
        long galaxyEnd;
    }

    private static final Map<UUID, State> MAP = new ConcurrentHashMap<UUID, State>();

    private VgStacks() {
    }

    private static State state(ServerPlayer player) {
        return MAP.computeIfAbsent(player.m_20148_(), k -> new State());
    }

    public static int warmth(ServerPlayer player) {
        State s = MAP.get(player.m_20148_());
        return s == null ? 0 : s.warmth;
    }

    public static int galaxy(ServerPlayer player) {
        State s = MAP.get(player.m_20148_());
        if (s == null || s.galaxy <= 0) {
            return 0;
        }
        return player.m_9236_().m_46467_() > s.galaxyEnd ? 0 : s.galaxy;
    }

    /** 暖意 +1（上限 4）。 */
    public static int addWarmth(ServerPlayer player, int add) {
        State s = state(player);
        s.warmth = Math.min(WARMTH_MAX, s.warmth + Math.max(1, add));
        apply(player);
        VgNetwork.sync(player);
        return s.warmth;
    }

    /** 星河 +1（上限 6），每次刷新 12s。 */
    public static int addGalaxy(ServerPlayer player, int add) {
        State s = state(player);
        s.galaxy = Math.min(GALAXY_MAX, Math.max(galaxy(player), 0) + Math.max(1, add));
        s.galaxyEnd = player.m_9236_().m_46467_() + GALAXY_LIFE;
        apply(player);
        VgNetwork.sync(player);
        return s.galaxy;
    }

    public static void clearGalaxy(ServerPlayer player) {
        State s = MAP.get(player.m_20148_());
        if (s == null || s.galaxy == 0) {
            return;
        }
        s.galaxy = 0;
        s.galaxyEnd = 0;
        apply(player);
        VgNetwork.sync(player);
    }

    public static void clearAll(ServerPlayer player) {
        MAP.remove(player.m_20148_());
        apply(player);
        VgNetwork.sync(player);
    }

    /** 每秒（或更频繁）检查星河是否过期。 */
    public static void tick(MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.m_6846_().m_11314_()) {
            State s = MAP.get(player.m_20148_());
            if (s == null) {
                continue;
            }
            if (s.galaxy > 0 && player.m_9236_().m_46467_() > s.galaxyEnd) {
                s.galaxy = 0;
                apply(player);
                VgNetwork.sync(player);
            }
        }
    }

    /** 把层数写进属性；层数为 0 时移除修饰符。 */
    private static void apply(ServerPlayer player) {
        State s = MAP.get(player.m_20148_());
        int w = s == null ? 0 : s.warmth;
        int g = s == null ? 0 : galaxy(player);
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
        AttributeModifier old = inst.m_22111_(id);
        if (old != null) {
            inst.m_22125_(old);
        }
        if (Math.abs(amount) > 1e-9) {
            inst.m_22118_(new AttributeModifier(id, name, amount, op));
        }
    }
}
