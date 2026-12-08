package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcBuffs;
import com.tearhpi.immortal.attribute.ModAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Mob;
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

    private static final Map<Mob, Boolean> TRACKED =
            Collections.synchronizedMap(new WeakHashMap<Mob, Boolean>());

    private VgEnemyMarks() {
    }

    public static void refreshPaint(Mob mob) {
        if (mob == null) {
            return;
        }
        AttributeInstance inst = mob.m_21051_(ModAttributes.IMMORTAL_ENEMY_EXTRA_PROTECTION.get());
        if (inst == null) {
            return;
        }
        int level = DlcBuffs.level(mob, VgBuffs.PAINT);
        inst.m_22120_(PAINT_ID);
        if (level > 0) {
            inst.m_22118_(new AttributeModifier(PAINT_ID, "vangogh:paint",
                    PAINT_PER_LEVEL * level, AttributeModifier.Operation.ADDITION));
            TRACKED.put(mob, Boolean.TRUE);
        }
    }

    public static void applyStall(Mob mob) {
        if (mob == null) {
            return;
        }
        AttributeInstance inst = mob.m_21051_(
                net.minecraft.world.entity.ai.attributes.Attributes.f_22279_);
        if (inst == null) {
            return;
        }
        inst.m_22120_(STALL_ID);
        inst.m_22118_(new AttributeModifier(STALL_ID, "vangogh:time_stall",
                -0.30, AttributeModifier.Operation.MULTIPLY_TOTAL));
        TRACKED.put(mob, Boolean.TRUE);
    }

    /** 服务端每 20 tick 调用：层数归零后移除残留属性。 */
    public static void sweep() {
        ArrayList<Mob> list;
        synchronized (TRACKED) {
            list = new ArrayList<Mob>(TRACKED.keySet());
        }
        for (Mob mob : list) {
            if (mob == null || !mob.m_6084_()) {
                TRACKED.remove(mob);
                continue;
            }
            if (DlcBuffs.level(mob, VgBuffs.PAINT) <= 0) {
                AttributeInstance inst = mob.m_21051_(
                        ModAttributes.IMMORTAL_ENEMY_EXTRA_PROTECTION.get());
                if (inst != null) {
                    inst.m_22120_(PAINT_ID);
                }
            }
            if (!DlcBuffs.has(mob, VgBuffs.TIME_STALL)) {
                AttributeInstance speed = mob.m_21051_(
                        net.minecraft.world.entity.ai.attributes.Attributes.f_22279_);
                if (speed != null) {
                    speed.m_22120_(STALL_ID);
                }
            }
            if (DlcBuffs.level(mob, VgBuffs.PAINT) <= 0 && !DlcBuffs.has(mob, VgBuffs.TIME_STALL)) {
                TRACKED.remove(mob);
            }
        }
    }
}
