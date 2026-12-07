package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcStats;
import com.tearhpi.immortal.attribute.ModAttributes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** 每 tick 刷新的属性：领域光环、专属天赋、通用天赋。 */
public final class VgStats {

    private VgStats() {
    }

    public static void refresh(ServerPlayer p) {
        try {
            boolean yellowDomain = false;
            boolean blueDomain = false;
            for (VgDomain.Dom d : VgDomain.active(p).values()) {
                if (VgDomain.inside(p, d)) {
                    if (d.yellow) {
                        yellowDomain = true;
                    } else {
                        blueDomain = true;
                    }
                }
            }

            boolean sunflower = VgTalents.has(p, VgTalents.SUNFLOWER);
            DlcStats.set(p, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), "vg_sun_atk",
                    sunflower && yellowDomain ? 0.20 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, Attributes.f_22283_, "vg_sun_aspd",
                    sunflower && yellowDomain ? 0.08 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            boolean starry = VgTalents.has(p, VgTalents.STARRY_RIVER);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_CRITICAL_CHANCE.get(), "vg_starry_crit",
                    starry && blueDomain ? 15.0 : 0.0, AttributeModifier.Operation.ADDITION);

            boolean cypress = VgTalents.has(p, VgTalents.CYPRESS)
                    && p.m_21223_() < p.m_21233_() * 0.5;
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_EXTRA_PROTECTION.get(), "vg_cypress_prot",
                    cypress ? -0.15 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, Attributes.f_22283_, "vg_cypress_aspd",
                    cypress ? 0.10 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            DlcStats.set(p, ModAttributes.IMMORTAL_MAX_HEALTH.get(), "vg_absinthe_hp",
                    VgTalents.has(p, VgTalents.ABSINTHE) ? -0.10 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            boolean night = isNight(p);
            boolean voidDim = isVoid(p);
            boolean cond = night || voidDim;
            double lightNow = p.m_21133_(ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get());
            double darkNow = p.m_21133_(ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get());
            boolean hasElement = lightNow > 0.001 || darkNow > 0.001;
            boolean rhone = VgTalents.has(p, VgTalents.RHONE);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), "vg_rhone_light",
                    rhone && cond && hasElement ? 0.25 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), "vg_rhone_dark",
                    rhone && cond && hasElement ? 0.25 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_EXTRA_MDAMAGE.get(), "vg_rhone_fallback",
                    rhone && cond && !hasElement ? 0.10 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

            DlcStats.set(p, ModAttributes.IMMORTAL_ATTACK_DAMAGE.get(), "vg_dom_atk",
                    yellowDomain ? 0.15 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, Attributes.f_22283_, "vg_dom_aspd",
                    yellowDomain ? 0.10 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_LIGHT.get(), "vg_dom_light",
                    blueDomain ? 0.25 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            DlcStats.set(p, ModAttributes.IMMORTAL_PLAYER_ELEMENT_MDAMAGE_DARKNESS.get(), "vg_dom_dark",
                    blueDomain ? 0.25 : 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        } catch (Throwable t) {
            VangoghDLC.LOGGER.warn("[Vangogh] 属性刷新异常", t);
        }
    }

    private static boolean isNight(ServerPlayer p) {
        long time = p.m_9236_().m_46467_() % 24000L;
        return time >= 13000L && time <= 23000L;
    }

    private static boolean isVoid(ServerPlayer p) {
        try {
            String path = p.m_9236_().m_46472_().m_135782_().m_135815_();
            return path.contains("void") || path.contains("unknown");
        } catch (Throwable ignored) {
            return false;
        }
    }

}
