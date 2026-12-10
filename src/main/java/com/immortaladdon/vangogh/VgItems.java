package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcRegistrar;
import com.tearhpi.immortal.effect.PlayerDebuffs;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** 5 件物品（依赖职业的两件会在使用时校验职业）。 */
public final class VgItems {

    private VgItems() {
    }

    private static boolean available(ServerPlayer player) {
        if (VgOrderGuard.eventsEnabled()) return true;
        player.m_5661_(Component.m_237113_("§7当前世界已暂停星夜画师的玩法。"), true);
        return false;
    }

    public static void register(DlcRegistrar r) {
        r.item("pigment_tube")
                .name("锡管颜料")
                .lore("拧开就能挤出梵高黄。")
                .stackSize(8)
                .consumable()
                .use((player, stack) -> {
                    if (!available(player)) return false;
                    if (!VgProf.is(player)) {
                        player.m_5661_(Component.m_237113_("§7只有星夜画师知道怎么调这管颜料。"), true);
                        return false;
                    }
                    VgProf.addPigment(player, 40);
                    player.m_5661_(Component.m_237113_("§6颜料 +40"), true);
                    return true;
                })
                .register();

        r.item("spare_canvas")
                .name("备用画布")
                .lore("把这一笔画坏的部分盖掉。")
                .stackSize(4)
                .consumable()
                .use((player, stack) -> {
                    if (!available(player)) return false;
                    try {
                        PlayerDebuffs.clear(player);
                    } catch (Throwable ignored) {
                    }
                    player.m_5634_(player.m_21233_() * 0.15f);
                    player.m_5661_(Component.m_237113_("§b画布覆盖：减益清除，生命 +15%"), true);
                    return true;
                })
                .register();

        r.item("palette_knife")
                .name("调色刀")
                .lore("不必等颜料堆满——一刀就够了。")
                .stackSize(1)
                .use((player, stack) -> {
                    if (!available(player)) return false;
                    if (!VgProf.is(player)) {
                        player.m_5661_(Component.m_237113_("§7只有星夜画师用得上这把刀。"), true);
                        return false;
                    }
                    VgProf.addPigment(player, 80);
                    player.m_5661_(Component.m_237113_("§e颜料灌满，下一击必引爆。"), true);
                    return true;
                })
                .register();

        r.item("absinthe")
                .name("苦艾酒")
                .lore("绿精灵。喝下去会看到更亮的黄。")
                .stackSize(4)
                .consumable()
                .use((player, stack) -> {
                    if (!available(player)) return false;
                    com.immortaldlc.core.DlcEffects.playerEffect(player,
                            net.minecraft.world.effect.MobEffects.f_19614_, 10.0, 2);
                    player.m_5661_(Component.m_237113_("§a苦艾酒：移动速度 +40%（10s）"), true);
                    return true;
                })
                .register();

        r.item("sketchbook")
                .name("写生册")
                .lore("上面记着每一幅你见过的画。")
                .stackSize(1)
                .use((player, stack) -> {
                    if (!available(player)) return false;
                    player.m_5661_(Component.m_237113_(
                            "§7星夜画集：收藏品图鉴可在收藏界面查看。"), true);
                    return false;
                })
                .register();
    }
}
