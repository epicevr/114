package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcPlayerData;
import com.immortaldlc.core.DlcStats;
import com.tearhpi.immortal.attribute.ModAttributes;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

/** 鸢尾花成长存储：每进节点永久随机强化（最多 8 层），支持序衡暂停/恢复不丢层。 */
final class VgIris {

    private static final String COUNT = "vg_iris";
    private static final int LIMIT = VgBalance.IRIS_MAX;

    private record Bonus(Supplier<Attribute> attribute, double amount, Operation operation) {}

    private static final List<Bonus> BONUSES = List.of(
            new Bonus(ModAttributes.IMMORTAL_ATTACK_DAMAGE, 0.08, Operation.MULTIPLY_TOTAL),
            new Bonus(ModAttributes.IMMORTAL_MAX_HEALTH, 0.10, Operation.MULTIPLY_TOTAL),
            new Bonus(ModAttributes.IMMORTAL_PLAYER_CRITICAL_CHANCE, 6.0, Operation.ADDITION),
            new Bonus(ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION, -0.05, Operation.MULTIPLY_TOTAL),
            new Bonus(ModAttributes.IMMORTAL_PLAYER_CRITICAL_DAMAGE, 0.12, Operation.ADDITION));

    private VgIris() {
    }

    private static int count(ServerPlayer player) {
        return Math.max(0, Math.min(LIMIT, DlcPlayerData.number(player, COUNT)));
    }

    private static String statKey(int slot) {
        return "vg_iris_" + slot;
    }

    private static String rollKey(int slot) {
        return "vg_iris_roll_" + slot;
    }

    static void onNodeStart(ServerPlayer player) {
        if (!VgTalents.has(player, VgTalents.IRISES)) {
            return;
        }
        int slot = count(player);
        if (slot >= LIMIT) {
            return;
        }
        int roll = ThreadLocalRandom.current().nextInt(BONUSES.size());
        DlcPlayerData.setNumber(player, rollKey(slot), roll + 1);
        DlcPlayerData.setNumber(player, COUNT, slot + 1);
        apply(player, slot, roll);
    }

    static void reconcile(ServerPlayer player) {
        boolean enabled = VgTalents.has(player, VgTalents.IRISES);
        int slots = count(player);
        for (int slot = 0; slot < slots; slot++) {
            int roll = storedRoll(player, slot);
            if (enabled && roll >= 0) {
                apply(player, slot, roll);
            }
        }
        if (!enabled) {
            clearApplied(player);
        }
    }

    private static int storedRoll(ServerPlayer player, int slot) {
        int stored = DlcPlayerData.number(player, rollKey(slot));
        if (stored > 0 && stored <= BONUSES.size()) {
            return stored - 1;
        }
        var id = DlcStats.id(statKey(slot));
        for (int roll = 0; roll < BONUSES.size(); roll++) {
            var attribute = player.m_21051_(BONUSES.get(roll).attribute().get());
            if (attribute != null && attribute.m_22111_(id) != null) {
                DlcPlayerData.setNumber(player, rollKey(slot), roll + 1);
                return roll;
            }
        }
        return -1;
    }

    private static void apply(ServerPlayer player, int slot, int roll) {
        Bonus bonus = BONUSES.get(roll);
        DlcStats.set(player, bonus.attribute().get(), statKey(slot), bonus.amount(), bonus.operation());
    }

    static void clearApplied(ServerPlayer player) {
        for (int slot = 0; slot < LIMIT; slot++) {
            String key = statKey(slot);
            for (Bonus bonus : BONUSES) {
                DlcStats.remove(player, bonus.attribute().get(), key);
            }
        }
    }

    static void endRun(ServerPlayer player) {
        clearApplied(player);
        DlcPlayerData.clear(player, COUNT);
        for (int slot = 0; slot < LIMIT; slot++) {
            DlcPlayerData.clear(player, rollKey(slot));
        }
    }
}
