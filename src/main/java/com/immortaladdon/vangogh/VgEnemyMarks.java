package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcBuffs;
import com.tearhpi.immortal.attribute.ModAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * 敌人侧的层数类减益（色斑 / 时滞）自行维护属性。
 *
 * <p>框架给 {@code DlcEffect} 挂的属性在实机上没有落到敌人身上（叠满层时
 * {@code IMMORTAL_ENEMY_EXTRA_PROTECTION} 仍是 1.0），所以这里按当前层数直接写修饰符。
 */
public final class VgEnemyMarks {

    /** 色斑：每层目标受到的伤害 +4%（属性基数 1.0，加法叠加）。 */
    private static final UUID PAINT_ID = UUID.fromString("6b7c1d20-9e34-4a58-b1c2-7d3f0e9a2b11");
    private static final double PAINT_PER_LEVEL = 0.04;

    /** 时滞：移速 -30%。 */
    private static final UUID STALL_ID = UUID.fromString("6b7c1d20-9e34-4a58-b1c2-7d3f0e9a2b12");
    private static final UUID SMEAR_HP_ID = UUID.fromString("3ad2c1b4-5e6f-4a71-8b9c-0d1e2f3a4b5c");
    private static final UUID SMEAR_HP_ID2 = UUID.fromString("3ad2c1b4-5e6f-4a71-8b9c-0d1e2f3a4b5d");

    private static final Map<LivingEntity, Boolean> TRACKED =
            Collections.synchronizedMap(new WeakHashMap<>());

    private VgEnemyMarks() {
    }

    public static void refreshPaint(Mob mob) {
        if (mob == null) {
            return;
        }
        int level = DlcBuffs.level(mob, VgBuffs.PAINT);
        if (level > 0) TRACKED.put(mob, Boolean.TRUE);
        AttributeInstance inst = mob.m_21051_(ModAttributes.IMMORTAL_ENEMY_EXTRA_PROTECTION.get());
        if (inst == null) {
            return;
        }
        inst.m_22120_(PAINT_ID);
        if (level > 0) {
            inst.m_22118_(new AttributeModifier(PAINT_ID, "vangogh:paint",
                    PAINT_PER_LEVEL * level, AttributeModifier.Operation.ADDITION));
        }
    }

    public static void applyStall(Mob mob) {
        if (mob == null) {
            return;
        }
        TRACKED.put(mob, Boolean.TRUE);
        AttributeInstance inst = mob.m_21051_(
                net.minecraft.world.entity.ai.attributes.Attributes.f_22279_);
        if (inst == null) {
            return;
        }
        inst.m_22120_(STALL_ID);
        inst.m_22118_(new AttributeModifier(STALL_ID, "vangogh:time_stall",
                -0.30, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    /** 同步涂抹层数对应的双最大生命修饰符。 */
    public static void refreshSmear(LivingEntity entity) {
        if (entity == null) return;
        int level = DlcBuffs.level(entity, VgBuffs.SMEAR);
        double amount = -0.05 * Math.min(8, Math.max(0, level));
        AttributeInstance vanilla = entity.m_21051_(net.minecraft.world.entity.ai.attributes.Attributes.f_22276_);
        AttributeInstance immortal = entity.m_21051_(ModAttributes.IMMORTAL_MAX_HEALTH.get());
        if (vanilla != null) {
            vanilla.m_22120_(SMEAR_HP_ID);
            if (amount != 0.0) vanilla.m_22118_(new AttributeModifier(SMEAR_HP_ID, "vangogh:smear_hp",
                    amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        if (immortal != null) {
            immortal.m_22120_(SMEAR_HP_ID2);
            if (amount != 0.0) immortal.m_22118_(new AttributeModifier(SMEAR_HP_ID2, "vangogh:smear_ihp",
                    amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        if (level > 0) TRACKED.put(entity, Boolean.TRUE);
    }

    /** Reconcile persisted modifiers when a mob is loaded from a chunk. */
    static void onEntityLoaded(LivingEntity entity, boolean eventsEnabled) {
        if (!eventsEnabled) {
            clearOwnedEffects(entity);
            return;
        }
        refreshSmear(entity);
        boolean paint = DlcBuffs.has(entity, VgBuffs.PAINT);
        boolean stall = DlcBuffs.has(entity, VgBuffs.TIME_STALL);
        if (paint || stall) TRACKED.put(entity, Boolean.TRUE);
        if (entity instanceof Mob mob) {
            if (paint) refreshPaint(mob);
            if (stall) applyStall(mob);
        }
    }

    public static void clearSmear(LivingEntity entity) {
        if (entity == null) return;
        DlcBuffs.remove(entity, VgBuffs.SMEAR);
        refreshSmear(entity);
    }

    private static List<LivingEntity> tracked() {
        synchronized (TRACKED) {
            return new ArrayList<>(TRACKED.keySet());
        }
    }

    static void clear(MinecraftServer server) {
        for (LivingEntity entity : tracked()) {
            if (entity != null && entity.m_20194_() == server) clearOwnedEffects(entity);
        }
    }

    private static void clearOwnedEffects(LivingEntity entity) {
        DlcBuffs.remove(entity, VgBuffs.PAINT);
        DlcBuffs.remove(entity, VgBuffs.TIME_STALL);
        clearSmear(entity);
        if (entity instanceof Mob mob) clearCombatModifiers(mob, true, true);
        TRACKED.remove(entity);
    }

    private static void clearCombatModifiers(Mob mob, boolean paint, boolean stall) {
        if (paint) {
            AttributeInstance protection = mob.m_21051_(ModAttributes.IMMORTAL_ENEMY_EXTRA_PROTECTION.get());
            if (protection != null) protection.m_22120_(PAINT_ID);
        }
        if (stall) {
            AttributeInstance speed = mob.m_21051_(net.minecraft.world.entity.ai.attributes.Attributes.f_22279_);
            if (speed != null) speed.m_22120_(STALL_ID);
        }
    }

    /** 服务端每 20 tick 调用：层数归零后移除残留属性。 */
    public static void sweep() {
        for (LivingEntity entity : tracked()) {
            if (entity == null || !entity.m_6084_()) {
                TRACKED.remove(entity);
                continue;
            }
            boolean paint = DlcBuffs.has(entity, VgBuffs.PAINT);
            boolean stall = DlcBuffs.has(entity, VgBuffs.TIME_STALL);
            refreshSmear(entity);
            if (entity instanceof Mob mob) clearCombatModifiers(mob, !paint, !stall);
            if (!paint && !stall && !DlcBuffs.has(entity, VgBuffs.SMEAR)) {
                TRACKED.remove(entity);
            }
        }
    }
}
