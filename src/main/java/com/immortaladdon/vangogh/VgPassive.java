package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcRegistrar;
import com.immortaldlc.core.DlcBuffs;
import com.immortaldlc.core.DlcCombat;
import com.immortaldlc.core.DlcEffects;
import com.tearhpi.immortal.combat.DamageContext;
import com.tearhpi.immortal.combat.DamageElement;
import com.tearhpi.immortal.profession.ProfessionCombat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** 职业被动「厚涂」：叠色斑 + 引爆。 */
public final class VgPassive {

    private static final Map<UUID, Long> READY = new ConcurrentHashMap<UUID, Long>();

    private VgPassive() {
    }

    public static void attach(DlcRegistrar r) {
        r.onMeleeHit((player, target, damage, origin) -> {
            if (!VgProf.is(player) || !(target instanceof Mob mob)) {
                return;
            }
            if (!ProfessionCombat.enemy(mob)) {
                return;
            }
            int level = DlcBuffs.stack(mob, VgBuffs.PAINT, 10.0);
            VgEnemyMarks.refreshPaint(mob);
            VgProf.addPigment(player, 4);
            PaintVfxNetwork.mark(player, mob);
            if (level >= cap(player)) {
                detonate(player, mob);
            }
        });
        r.onCritical((player, target, ctx) -> {
            if (!VgProf.is(player) || !(target instanceof Mob mob)) {
                return;
            }
            DlcBuffs.stack(mob, VgBuffs.PAINT, 10.0);
            VgEnemyMarks.refreshPaint(mob);
            VgProf.addPigment(player, 4);
            PaintVfxNetwork.mark(player, mob);
        });
    }

    public static int cap(ServerPlayer player) {
        return VgProf.upgraded(player) ? 12 : 8;
    }

    /** 厚涂引爆：返回是否真的引爆。 */
    public static boolean detonate(ServerPlayer player, Mob mob) {
        long now = player.m_9236_().m_46467_();
        UUID id = player.m_20148_();
        Long ready = READY.get(id);
        if (ready != null && now < ready) {
            return false;
        }
        boolean upgraded = VgProf.upgraded(player);
        READY.put(id, now + (upgraded ? 24L : 30L));

        boolean yellow = VgProf.yellow(player);
        DamageElement element = yellow ? DamageElement.LIGHT : DamageElement.DARKNESS;
        double mult = upgraded ? 6.2 : 4.8;
        if (yellow && VgTalents.has(player, VgTalents.SUNFLOWER)) {
            mult *= 1.4;
        }

        DamageContext ctx = DlcCombat.skill(player, mob, element, mult);
        if (DlcBuffs.has(player, VgBuffs.SELF_PORTRAIT)) {
            ctx.setCriticalHit(true);
            ctx.multiplyFinalDamage("vangogh:self_portrait", 2.0);
        }
        DlcCombat.hit(ctx);

        if (!yellow) {
            double splash = mult * 0.5;
            double radius = 4.0 + (VgTalents.has(player, VgTalents.STARRY_RIVER) ? 2.0 : 0.0);
            for (LivingEntity other : mob.m_9236_().m_45976_(Mob.class,
                    mob.m_20191_().m_82400_(radius))) {
                if (other == mob || !(other instanceof Mob) || !ProfessionCombat.enemy((Mob) other)) {
                    continue;
                }
                DlcCombat.hitSkill(player, other, element, splash);
                DlcBuffs.apply(other, VgBuffs.PAINT, 10.0, 2);
                if (other instanceof Mob splashTarget) {
                    VgEnemyMarks.refreshPaint(splashTarget);
                }
                PaintVfxNetwork.mark(player, other);
            }
        } else {
            double heal = player.m_21233_() * (upgraded ? 0.04 : 0.03);
            if (VgTalents.has(player, VgTalents.SUNFLOWER)) {
                heal += player.m_21233_() * 0.05;
            }
            DlcEffects.heal(player, heal);
        }

        DlcBuffs.remove(mob, VgBuffs.PAINT);
        VgProf.addPigment(player, 6);
        PaintVfxNetwork.detonate(player, mob, yellow,
                4.0 + (!yellow && VgTalents.has(player, VgTalents.STARRY_RIVER) ? 2.0 : 0.0));
        return true;
    }

}
