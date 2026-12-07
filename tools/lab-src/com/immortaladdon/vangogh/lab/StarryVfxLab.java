package com.immortaladdon.vangogh.lab;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.common.Mod;

/** Independent client VFX harness, with no gameplay registration or framework substitute. */
@Mod("vangogh")
public final class StarryVfxLab {
    public StarryVfxLab() {
        LogUtils.getLogger().info("[StarryVfxLab] Visual harness loaded; use /starryvfx play or stop. Do not co-install vangogh DLC.");
    }
}
