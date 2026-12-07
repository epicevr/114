package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcApi;
import com.immortaldlc.api.DlcRegistrar;
import com.mojang.logging.LogUtils;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/** 星夜画师：攒颜料 → 翻转色调 → 厚涂引爆的梵高主题职业。 */
@Mod(VangoghDLC.MODID)
public final class VangoghDLC {

    public static final String MODID = "vangogh";
    public static final String NS = "vangogh";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static DlcRegistrar R;

    public VangoghDLC(FMLJavaModLoadingContext context) {
        IEventBus bus = context.getModEventBus();
        StarryVfxNetwork.register();
        DomainPaintNetwork.register();
        PaintVfxNetwork.register();
        try {
            VgNetwork.register();
            R = DlcApi.registrar(NS);
            R.packName("星夜画师");
            VgBuffs.register(R);
            VgProf.register(R);
            VgTalents.register(R);
            VgItems.register(R);
            VgTreasures.register(R);
            VgEvents.attach(R);
        } catch (Throwable t) {
            LOGGER.error("[Vangogh] 内容注册失败", t);
        }
        bus.addListener(VgEvents::commonSetup);
    }
}
