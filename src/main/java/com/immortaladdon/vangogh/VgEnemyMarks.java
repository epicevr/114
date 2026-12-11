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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * 敌人侧的状态与属性维护：色斑（含干裂画布烙印）、时滞、涂抹（小怪消磨上限 / Boss 颜料侵蚀）。
 */
public final class VgEnemyMarks {

    private static final UUID PAINT_ID = UUID.fromString("6b7c1d20-9e34-4a58-b1c2-7d3f0e9a2b11");
    private static final UUID STALL_ID = UUID.fromString("6b7c1d20-9e34-4a58-b1c2-7d3f0e9a2b12");
    private static final UUID SMEAR_HP_ID = UUID.fromString("3ad2c1b4-5e6f-4a71-8b9c-0d1e2f3a4b5c");
    private static final UUID SMEAR_HP_ID2 = UUID.fromString("3ad2c1b4-5e6f-4a71-8b9c-0d1e2f3a4b5d");

    private static final class MarkState {
        boolean upgraded;
        long crackedEnd;
        long nextCrackedBonus;
    }

    private static final Map<LivingEntity, MarkState> TRACKED =
            Collections.synchronizedMap(new WeakHashMap<>());

    private VgEnemyMarks() {
    }

    private static MarkState state(LivingEntity entity) {
        synchronized (TRACKED) {
            return TRACKED.computeIfAbsent(entity, ignored -> new MarkState());
        }
    }

    private static MarkState find(LivingEntity entity) {
        synchronized (TRACKED) {
            return TRACKED.get(entity);
        }
    }

    public static void refreshPaint(Mob mob) {
        refreshPaint(mob, false);
    }

    /** 刷新色斑与干裂画布提供的受伤加深修饰符（取二者较高值，消除引爆清层真空期）。 */
    public static void refreshPaint(Mob mob, boolean upgraded) {
        if (mob == null) {
            return;
        }
        MarkState st = state(mob);
        if (upgraded) {
            st.upgraded = true;
        }
        int level = Math.min(VgBalance.PAINT_CAP, DlcBuffs.level(mob, VgBuffs.PAINT));
        double per = st.upgraded ? VgBalance.PAINT_VULN_UPGRADED : VgBalance.PAINT_VULN_BASE;
        double paintVuln = level > 0 ? per * level : 0.0;
        long now = mob.m_9236_().m_46467_();
        double crackedVuln = now < st.crackedEnd
                ? (st.upgraded ? VgBalance.CRACKED_VULN_UPGRADED : VgBalance.CRACKED_VULN_BASE)
                : 0.0;
        double total = Math.max(paintVuln, crackedVuln);

        AttributeInstance inst = mob.m_21051_(ModAttributes.IMMORTAL_ENEMY_EXTRA_PROTECTION.get());
        if (inst == null) {
            return;
        }
        inst.m_22120_(PAINT_ID);
        if (total > 1.0e-9) {
            inst.m_22118_(new AttributeModifier(PAINT_ID, "vangogh:paint",
                    total, AttributeModifier.Operation.ADDITION));
        }
    }

    /** 引爆后挂上 6s「干裂画布」：保留一半满层易伤，且攻击时加速叠层。 */
    public static void applyCrackedCanvas(Mob mob, boolean upgraded) {
        if (mob == null) {
            return;
        }
        MarkState st = state(mob);
        st.upgraded = upgraded || st.upgraded;
        st.crackedEnd = mob.m_9236_().m_46467_() + VgBalance.CRACKED_CANVAS_TICKS;
        refreshPaint(mob, st.upgraded);
    }

    public static boolean hasCrackedCanvas(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        MarkState st = find(entity);
        return st != null && entity.m_9236_().m_46467_() < st.crackedEnd;
    }

    public static boolean isMarked(LivingEntity entity) {
        return entity != null && (DlcBuffs.level(entity, VgBuffs.PAINT) > 0 || hasCrackedCanvas(entity));
    }

    /** 命中带干裂画布的目标时，每 0.5s 允许额外多叠 1 层色斑。 */
    public static boolean tryConsumeCrackedBonus(Mob mob) {
        if (mob == null) {
            return false;
        }
        MarkState st = find(mob);
        if (st == null) {
            return false;
        }
        long now = mob.m_9236_().m_46467_();
        if (now >= st.crackedEnd || now < st.nextCrackedBonus) {
            return false;
        }
        st.nextCrackedBonus = now + VgBalance.CRACKED_BONUS_STACK_CD;
        return true;
    }

    public static void applyStall(Mob mob) {
        if (mob == null) {
            return;
        }
        state(mob);
        AttributeInstance inst = mob.m_21051_(
                net.minecraft.world.entity.ai.attributes.Attributes.f_22279_);
        if (inst == null) {
            return;
        }
        inst.m_22120_(STALL_ID);
        inst.m_22118_(new AttributeModifier(STALL_ID, "vangogh:time_stall",
                -0.30, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    /** 同步涂抹层数对应的双最大生命修饰符（Boss 不压低最大生命，改走颜料侵蚀易伤与破防）。 */
    public static void refreshSmear(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        int level = Math.min(VgBalance.SMEAR_MAX, Math.max(0, DlcBuffs.level(entity, VgBuffs.SMEAR)));
        boolean boss = VgDomain.isBoss(entity);
        double amount = (level > 0 && !boss) ? VgBalance.SMEAR_HP_PER * level : 0.0;
        AttributeInstance vanilla = entity.m_21051_(net.minecraft.world.entity.ai.attributes.Attributes.f_22276_);
        AttributeInstance immortal = entity.m_21051_(ModAttributes.IMMORTAL_MAX_HEALTH.get());
        if (vanilla != null) {
            vanilla.m_22120_(SMEAR_HP_ID);
            if (amount != 0.0) {
                vanilla.m_22118_(new AttributeModifier(SMEAR_HP_ID, "vangogh:smear_hp",
                        amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        }
        if (immortal != null) {
            immortal.m_22120_(SMEAR_HP_ID2);
            if (amount != 0.0) {
                immortal.m_22118_(new AttributeModifier(SMEAR_HP_ID2, "vangogh:smear_ihp",
                        amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
        }
        if (level > 0) {
            state(entity);
        }
    }

    /** Boss 身上的「颜料侵蚀」（涂抹）层数（0..8）。 */
    public static int bossSmearLevel(LivingEntity entity) {
        if (entity == null || !VgDomain.isBoss(entity)) {
            return 0;
        }
        return Math.min(VgBalance.SMEAR_MAX, Math.max(0, DlcBuffs.level(entity, VgBuffs.SMEAR)));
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
        if (paint || stall) {
            state(entity);
        }
        if (entity instanceof Mob mob) {
            if (paint) {
                refreshPaint(mob, false);
            }
            if (stall) {
                applyStall(mob);
            }
        }
    }

    public static void clearSmear(LivingEntity entity) {
        if (entity == null) {
            return;
        }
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
            if (entity != null && entity.m_20194_() == server) {
                clearOwnedEffects(entity);
            }
        }
    }

    private static void clearOwnedEffects(LivingEntity entity) {
        DlcBuffs.remove(entity, VgBuffs.PAINT);
        DlcBuffs.remove(entity, VgBuffs.TIME_STALL);
        clearSmear(entity);
        if (entity instanceof Mob mob) {
            clearCombatModifiers(mob, true, true);
        }
        synchronized (TRACKED) {
            TRACKED.remove(entity);
        }
    }

    private static void clearCombatModifiers(Mob mob, boolean paint, boolean stall) {
        if (paint) {
            AttributeInstance protection = mob.m_21051_(ModAttributes.IMMORTAL_ENEMY_EXTRA_PROTECTION.get());
            if (protection != null) {
                protection.m_22120_(PAINT_ID);
            }
        }
        if (stall) {
            AttributeInstance speed = mob.m_21051_(net.minecraft.world.entity.ai.attributes.Attributes.f_22279_);
            if (speed != null) {
                speed.m_22120_(STALL_ID);
            }
        }
    }

    /** 服务端每 20 tick 调用：层数与干裂画布过期后移除残留属性。 */
    public static void sweep() {
        for (LivingEntity entity : tracked()) {
            if (entity == null || !entity.m_6084_()) {
                synchronized (TRACKED) {
                    TRACKED.remove(entity);
                }
                continue;
            }
            boolean paint = DlcBuffs.has(entity, VgBuffs.PAINT);
            boolean cracked = hasCrackedCanvas(entity);
            boolean stall = DlcBuffs.has(entity, VgBuffs.TIME_STALL);
            refreshSmear(entity);
            if (entity instanceof Mob mob) {
                if (paint || cracked) {
                    refreshPaint(mob, false);
                } else {
                    clearCombatModifiers(mob, true, false);
                }
                if (!stall) {
                    clearCombatModifiers(mob, false, true);
                }
            }
            if (!paint && !cracked && !stall && !DlcBuffs.has(entity, VgBuffs.SMEAR)) {
                synchronized (TRACKED) {
                    TRACKED.remove(entity);
                }
            }
        }
    }
}
