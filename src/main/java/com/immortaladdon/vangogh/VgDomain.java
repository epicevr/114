package com.immortaladdon.vangogh;

import com.immortaldlc.api.DlcFx;
import com.immortaldlc.core.DlcBuffs;
import com.immortaldlc.core.DlcCombat;
import com.immortaldlc.core.DlcEffects;
import com.immortaldlc.core.Mc;
import com.tearhpi.immortal.attribute.ModAttributes;
import com.tearhpi.immortal.combat.DamageElement;
import com.tearhpi.immortal.effect.PlayerDebuffs;
import com.tearhpi.immortal.item.prop.PropRuntime;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** 「星夜 / 向日葵」领域：服务器 tick 驱动，粒子用框架 DlcFx 下发。 */
public final class VgDomain {

    static final class Dom {
        UUID caster;
        ResourceKey<Level> dim;
        long endTick;
        long nextMark;
        long nextHeal;
        long nextGalaxy;
        long nextPurify;
        long nextFx;
        double radius;
        int level;
        boolean yellow;
        final Set<UUID> galaxyBuffed = new HashSet<UUID>();
    }

    private static final Map<UUID, Dom> ACTIVE = new ConcurrentHashMap<UUID, Dom>();

    private VgDomain() {
    }

    public static Map<UUID, Dom> active() {
        return ACTIVE;
    }

    public static boolean isYellow(ServerPlayer player) {
        Dom d = ACTIVE.get(player.m_20148_());
        return d != null && d.yellow;
    }

    public static boolean inside(ServerPlayer player, Dom d) {
        if (d == null || d.caster == null) {
            return false;
        }
        MinecraftServer server = player.m_20194_();
        if (server == null) {
            return false;
        }
        for (ServerPlayer caster : server.m_6846_().m_11314_()) {
            if (caster != null && caster.m_20148_().equals(d.caster)) {
                return caster.m_9236_() == player.m_9236_()
                        && caster.m_20275_(player.m_20185_(), player.m_20186_(), player.m_20189_())
                        <= d.radius * d.radius;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- cast

    public static boolean begin(ServerPlayer player, int level) {
        UUID id = player.m_20148_();
        if (ACTIVE.containsKey(id)) {
            player.m_5661_(Component.m_237113_("§e星夜领域已在生效中"), true);
            return false;
        }
        int pigment = VgProf.pigment(player);
        int bonus = Math.min(5, pigment / 20);
        boolean yellow = pigment >= VgProf.YELLOW_THRESHOLD;
        VgProf.setPigment(player, 0);

        Dom d = new Dom();
        d.caster = id;
        d.dim = player.m_9236_().m_46472_();
        d.level = Math.max(1, level);
        d.yellow = yellow;
        double range = Math.max(0.1, player.m_21133_(ModAttributes.IMMORTAL_PLAYER_SKILL_RANGE.get()));
        d.radius = ((yellow ? 10.0 : 12.0) * range) + bonus;
        long seconds = (yellow ? VgSkill.YELLOW_SECONDS : VgSkill.BLUE_SECONDS) + bonus;
        long now = player.m_9236_().m_46467_();
        d.endTick = now + seconds * 20L;
        d.nextMark = now;
        d.nextHeal = now;
        d.nextGalaxy = now;
        d.nextPurify = now;
        d.nextFx = now;
        ACTIVE.put(id, d);

        pulse(player, d, yellow ? 1.6 : 2.0, 2);
        player.m_5661_(Component.m_237113_(yellow
                ? "§6向日葵升起：光在某处苏醒。"
                : "§9星夜降临：时间被抽走了。"), true);
        VangoghDLC.LOGGER.info("[Vangogh] 领域开启 player={} yellow={} r={} dur={}s pigment={}",
                player.m_7755_().getString(), yellow, (int) d.radius, seconds, pigment);
        return true;
    }

    private static void pulse(ServerPlayer caster, Dom d, double ratio, int marks) {
        for (LivingEntity enemy : Mc.enemiesIn(caster, d.radius)) {
            DlcCombat.hitSkill(caster, enemy, element(d), ratio);
            if (marks > 0) {
                DlcBuffs.apply(enemy, VgBuffs.PAINT, 10.0, Math.min(VgBuffs.PAINT.maxLevel(), marks));
                DlcBuffs.apply(enemy, VgBuffs.TIME_STALL, 1.2, 1);
            }
        }
    }

    private static DamageElement element(Dom d) {
        return d.yellow ? DamageElement.LIGHT : DamageElement.DARKNESS;
    }

    // ---------------------------------------------------------------- tick

    public static void tick(ServerPlayer player) {
        Dom d = ACTIVE.get(player.m_20148_());
        if (d == null || !player.m_6084_()) {
            return;
        }
        if (!player.m_9236_().m_46472_().equals(d.dim)) {
            end(player, d);
            return;
        }
        long now = player.m_9236_().m_46467_();
        if (now >= d.endTick) {
            end(player, d);
            return;
        }

        if (now >= d.nextMark) {
            d.nextMark = now + 20L;
            int marks = 1 + (d.yellow || !VgTalents.has(player, VgTalents.STARRY_RIVER) ? 0 : 1);
            for (LivingEntity enemy : Mc.enemiesIn(player, d.radius)) {
                DlcBuffs.apply(enemy, VgBuffs.PAINT, 10.0,
                        Math.min(VgBuffs.PAINT.maxLevel(), marks));
                DlcBuffs.apply(enemy, VgBuffs.TIME_STALL, 1.0, 1);
            }
        }
        if (!d.yellow && now >= d.nextHeal) {
            d.nextHeal = now + 6L;
            for (ServerPlayer mate : matesIn(player, d)) {
                if (mate.m_21223_() < mate.m_21233_()) {
                    DlcEffects.heal(mate, mate.m_21233_() * 0.015);
                }
            }
        }
        if (!d.yellow && now >= d.nextGalaxy) {
            d.nextGalaxy = now + 20L;
            for (ServerPlayer mate : matesIn(player, d)) {
                DlcBuffs.apply(mate, VgBuffs.GALAXY, 12.0,
                        Math.min(VgBuffs.GALAXY.maxLevel(), DlcBuffs.level(mate, VgBuffs.GALAXY) + 1));
            }
        }
        if (now >= d.nextPurify) {
            d.nextPurify = now + 40L;
            for (ServerPlayer mate : matesIn(player, d)) {
                try {
                    PlayerDebuffs.clear(mate);
                    PropRuntime.purify(mate, 6);
                } catch (Throwable ignored) {
                }
            }
        }
        if (now >= d.nextFx) {
            d.nextFx = now + 10L;
            int color = d.yellow ? 0xF2C230 : 0x1F3F8F;
            DlcFx.burst()
                    .at(player.m_20185_(), player.m_20186_() + 0.15, player.m_20189_())
                    .color(color)
                    .count(d.yellow ? 18 : 26)
                    .spawnRadius((float) Math.min(12.0, d.radius))
                    .life(30)
                    .size(0.35f)
                    .emit(player.m_9236_());
        }
    }

    public static void end(ServerPlayer player, Dom d) {
        ACTIVE.remove(player.m_20148_());
        for (ServerPlayer mate : matesIn(player, d)) {
            DlcBuffs.remove(mate, VgBuffs.GALAXY);
        }
        if (player.m_6084_()) {
            DlcFx.burst().at(player.m_20185_(), player.m_20186_() + 0.3, player.m_20189_())
                    .color(0x0B1B3A).count(40).spawnRadius(3.0f).life(40).emit(player.m_9236_());
        }
    }

    public static void abort(ServerPlayer player) {
        Dom d = ACTIVE.remove(player.m_20148_());
        if (d != null && player.m_6084_()) {
            end(player, d);
        }
    }

    // ---------------------------------------------------------------- helpers

    static java.util.List<ServerPlayer> matesIn(ServerPlayer caster, Dom d) {
        java.util.ArrayList<ServerPlayer> out = new java.util.ArrayList<ServerPlayer>();
        MinecraftServer server = caster.m_20194_();
        if (server == null) {
            return out;
        }
        for (ServerPlayer mate : server.m_6846_().m_11314_()) {
            if (mate == null || !mate.m_6084_() || mate.m_5833_()) {
                continue;
            }
            if (!mate.m_9236_().m_46472_().equals(d.dim)) {
                continue;
            }
            if (mate.m_20275_(caster.m_20185_(), caster.m_20186_(), caster.m_20189_())
                    <= d.radius * d.radius) {
                out.add(mate);
            }
        }
        return out;
    }

    /** 供状态刷新使用：玩家是否处在任意有效领域内。 */
    public static Dom domOf(ServerPlayer player) {
        return ACTIVE.get(player.m_20148_());
    }

    static void clear() {
        ACTIVE.clear();
    }

    /** 标记数据（留给自检观察）。 */
    public static int markOf(LivingEntity entity) {
        return DlcBuffs.level(entity, VgBuffs.PAINT);
    }
}
