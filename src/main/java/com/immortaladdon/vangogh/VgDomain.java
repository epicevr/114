package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcBuffs;
import com.immortaldlc.core.DlcCombat;
import com.immortaldlc.core.DlcEffects;
import com.immortaldlc.core.Mc;
import com.tearhpi.immortal.attribute.ModAttributes;
import com.tearhpi.immortal.combat.DamageElement;
import com.tearhpi.immortal.effect.PlayerDebuffs;
import com.tearhpi.immortal.item.prop.PropRuntime;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.level.Level;

/** 「星夜 / 向日葵」领域：玩法由原回调驱动，蓝色演出独立同步。 */
public final class VgDomain {

    static final class Dom {
        UUID caster;
        MinecraftServer server;
        ServerLevel world;
        ResourceKey<Level> dim;
        long startTick;
        long endTick;
        long nextVfx;
        long seed;
        float yaw;
        double x, y, z;
        long nextMark;
        long nextHeal;
        long nextGalaxy;
        long nextPurify;
        long nextFx;
        long nextSmear;
        long nextYellowHeal;
        double radius;
        int level;
        boolean yellow;
        int portrait;
        boolean river, visualStopped;
        final Set<UUID> galaxyBuffed = new HashSet<UUID>();
        final Set<UUID> watching = new HashSet<>();
        final Set<UUID> everWatching = new HashSet<>();
    }

    private static final Map<MinecraftServer, Map<UUID, Dom>> ACTIVE = new ConcurrentHashMap<>();
    /** 「涂抹」压低最大生命用的修饰符 UUID。 */
    private static final UUID SMEAR_HP_ID = UUID.fromString("3ad2c1b4-5e6f-4a71-8b9c-0d1e2f3a4b5c");
    private static final UUID SMEAR_HP_ID2 = UUID.fromString("3ad2c1b4-5e6f-4a71-8b9c-0d1e2f3a4b5d");

    private VgDomain() {
    }

    public static Map<UUID, Dom> active() {
        Map<UUID, Dom> snapshot = new HashMap<>();
        ACTIVE.values().forEach(snapshot::putAll);
        return snapshot;
    }

    public static Map<UUID, Dom> active(ServerPlayer player) {
        MinecraftServer server = player.m_20194_();
        Map<UUID, Dom> domains = server == null ? null : ACTIVE.get(server);
        return domains == null ? java.util.Collections.emptyMap() : java.util.Collections.unmodifiableMap(domains);
    }

    private static Map<UUID, Dom> active(MinecraftServer server) {
        return ACTIVE.computeIfAbsent(server, ignored -> new ConcurrentHashMap<>());
    }

    private static Dom get(ServerPlayer player) {
        MinecraftServer server = player.m_20194_();
        Map<UUID, Dom> domains = server == null ? null : ACTIVE.get(server);
        return domains == null ? null : domains.get(player.m_20148_());
    }

    public static boolean inside(ServerPlayer player, Dom d) {
        if (d == null || d.caster == null) {
            return false;
        }
        MinecraftServer server = player.m_20194_();
        if (server == null || server != d.server || player.m_9236_() != d.world) {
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
        MinecraftServer server = player.m_20194_();
        if (server == null) return false;
        if (active(server).containsKey(id)) {
            player.m_5661_(Component.m_237113_("§e星夜领域已在生效中"), true);
            return false;
        }
        int pigment = VgProf.pigment(player);
        int bonus = Math.min(5, pigment / 20);
        boolean yellow = pigment >= VgProf.YELLOW_THRESHOLD;
        VgProf.setPigment(player, 0);

        Dom d = new Dom();
        d.caster = id;
        d.server = server;
        d.world = (ServerLevel) player.m_9236_();
        d.dim = player.m_9236_().m_46472_();
        d.level = Math.max(1, level);
        d.yellow = yellow;
        d.river = VgTalents.has(player, VgTalents.STARRY_RIVER);
        double range = Math.max(0.1, player.m_21133_(ModAttributes.IMMORTAL_PLAYER_SKILL_RANGE.get()));
        d.radius = ((yellow ? 10.0 : 12.0) * range) + bonus;
        long seconds = (yellow ? VgSkill.YELLOW_SECONDS : VgSkill.BLUE_SECONDS) + bonus;
        long now = player.m_9236_().m_46467_();
        d.startTick = now;
        d.endTick = now + seconds * 20L;
        d.nextVfx = now + 20L;
        d.seed = java.util.concurrent.ThreadLocalRandom.current().nextLong();
        d.portrait = com.immortaladdon.vangogh.vfx.EasterPortrait.choose(
                java.util.concurrent.ThreadLocalRandom.current().nextInt(10), d.world.m_46461_());
        d.yaw = player.m_146908_();
        d.nextMark = now;
        d.nextHeal = now;
        d.nextGalaxy = now;
        d.nextPurify = now;
        d.nextFx = now;
        d.nextSmear = now;
        d.nextYellowHeal = now;
        active(server).put(id, d);
        syncVfx(player, d, now);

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
                if (enemy instanceof Mob paintTarget) {
                    VgEnemyMarks.refreshPaint(paintTarget);
                }
                PaintVfxNetwork.mark(caster, enemy);
                DlcBuffs.apply(enemy, VgBuffs.TIME_STALL, 1.2, 1);
            }
        }
    }

    private static DamageElement element(Dom d) {
        return d.yellow ? DamageElement.LIGHT : DamageElement.DARKNESS;
    }

    /** BOSS 判定：本体 LEADER 级敌人 + 原版两个 BOSS。 */
    private static boolean isBoss(LivingEntity enemy) {
        if (enemy instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || enemy instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) {
            return true;
        }
        if (!(enemy instanceof Mob mob)) {
            return false;
        }
        try {
            com.tearhpi.immortal.enemy.EnemyDefinition def =
                    com.tearhpi.immortal.enemy.EnemyRegistry.of(mob);
            return def != null && def.rank() == com.tearhpi.immortal.enemy.EnemyRank.LEADER;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------------------------------------------------------- tick

    public static void tick(ServerPlayer player) {
        Dom d = get(player);
        if (d == null || !player.m_6084_()) {
            return;
        }
        if (!d.yellow && !VgProf.is(player)) {
            end(player, d);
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
                if (enemy instanceof Mob markTarget) {
                    VgEnemyMarks.refreshPaint(markTarget);
                }
                PaintVfxNetwork.mark(player, enemy);
                DlcBuffs.apply(enemy, VgBuffs.TIME_STALL, 1.0, 1);
                if (enemy instanceof Mob stallTarget) {
                    VgEnemyMarks.applyStall(stallTarget);
                }
            }
        }
        // 「涂抹」：领域内每 1.5s 叠 1 层（最高 8 层），每层 −5% 生命上限；每次叠层 5% 概率直接清空生命。BOSS 免疫
        if (now >= d.nextSmear) {
            d.nextSmear = now + 30L;
            for (LivingEntity enemy : Mc.enemiesIn(player, d.radius)) {
                if (isBoss(enemy)) {
                    continue;
                }
                DlcBuffs.apply(enemy, VgBuffs.SMEAR, 6.0,
                        Math.min(VgBuffs.SMEAR.maxLevel(), DlcBuffs.level(enemy, VgBuffs.SMEAR) + 1));
                // 直接消磨生命上限：同时压 原版 MAX_HEALTH 与本体的 IMMORTAL_MAX_HEALTH
                int smearLevel = DlcBuffs.level(enemy, VgBuffs.SMEAR);
                if (smearLevel > 0) {
                    double amount = -0.05 * Math.min(8, smearLevel);
                    AttributeInstance vanillaHp = enemy.m_21051_(
                            net.minecraft.world.entity.ai.attributes.Attributes.f_22276_);
                    if (vanillaHp != null) {
                        vanillaHp.m_22120_(SMEAR_HP_ID);
                        vanillaHp.m_22118_(new AttributeModifier(SMEAR_HP_ID, "vangogh:smear_hp",
                                amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
                    }
                    AttributeInstance immortalHp = enemy.m_21051_(
                            ModAttributes.IMMORTAL_MAX_HEALTH.get());
                    if (immortalHp != null) {
                        immortalHp.m_22120_(SMEAR_HP_ID2);
                        immortalHp.m_22118_(new AttributeModifier(SMEAR_HP_ID2, "vangogh:smear_ihp",
                                amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
                    }

                }
                if (player.m_9236_().f_46441_.m_188501_() < 0.05F) {
                    DlcCombat.hitSkill(player, enemy, element(d), 9999.0);
                }
            }
        }
        // 向日葵领域：每 1 秒回复队友 8% 生命上限
        if (d.yellow && now >= d.nextYellowHeal) {
            d.nextYellowHeal = now + 20L;
            for (ServerPlayer mate : matesIn(player, d)) {
                DlcEffects.heal(mate, mate.m_21233_() * 0.08);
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
                VgStacks.addGalaxy(mate, 1);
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

    }

    public static void end(ServerPlayer player, Dom d) {
        Map<UUID, Dom> domains = ACTIVE.get(d.server);
        if (domains == null || !domains.remove(d.caster, d)) return;
        stopVfx(d);
        for (ServerPlayer mate : matesIn(player, d)) {
            VgStacks.clearGalaxy(mate);
        }

    }

    public static void abort(ServerPlayer player) {
        Dom d = get(player);
        if (d != null) {
            end(player, d);
        }
    }

    /** Independent audit: the framework may stop ticking a dead/offline/former profession. */
    static void tickVfx(MinecraftServer server) {
        Map<UUID, Dom> domains = ACTIVE.get(server);
        if (domains != null) for (Dom d : domains.values()) {
            if (d.visualStopped) continue;
            ServerPlayer caster = StarryVfxNetwork.find(server, d.caster);
            long now = d.world.m_46467_();
            if (caster == null || !caster.m_6084_() || caster.m_9236_() != d.world
                    || !VgProf.is(caster) || now >= d.endTick) {
                if (d.yellow) stopVfx(d); // Presentation cleanup only; original yellow gameplay lifecycle remains intact.
                else if (caster != null) end(caster, d);
                else if (domains.remove(d.caster, d)) stopVfx(d);
            } else if (now >= d.nextVfx) {
                d.nextVfx = now + 20L;
                syncVfx(caster, d, now);
            }
        }
        StarryVfxNetwork.flush(server);
        DomainPaintNetwork.flush(server);
    }

    private static StarryVfxNetwork.Packet packet(Dom d, long now, boolean stop) {
        int duration = (int) Math.min(Integer.MAX_VALUE, d.endTick - d.startTick);
        int age = (int) Math.max(0L, Math.min(duration, now - d.startTick));
        return new StarryVfxNetwork.Packet(d.caster, d.seed, d.x, d.y, d.z, d.yaw,
                (float) d.radius, age, duration, stop);
    }

    private static void syncVfx(ServerPlayer caster, Dom d, long now) {
        d.x = caster.m_20185_(); d.y = caster.m_20186_(); d.z = caster.m_20189_();
        StarryVfxNetwork.Packet state = packet(d, now, false);
        for (ServerPlayer viewer : d.server.m_6846_().m_11314_()) {
            UUID id = viewer.m_20148_();
            double distance = d.watching.contains(id) ? 96.0 : 64.0;
            boolean visible = viewer.m_9236_() == d.world
                    && viewer.m_20275_(d.x, d.y, d.z) <= distance * distance;
            if (visible) {
                d.watching.add(id);
                d.everWatching.add(id);
                if (!d.yellow) StarryVfxNetwork.queue(d.server, id, state);
                DomainPaintNetwork.queue(d.server, id, paintPacket(d, now, false));
            } else if (d.watching.remove(id)) {
                StarryVfxNetwork.withdraw(d.server, id, d.caster);
                DomainPaintNetwork.withdraw(d.server, id, d.caster);
            }
        }
    }

    private static DomainPaintNetwork.Packet paintPacket(Dom d,long now,boolean stop) {
        var p=packet(d,now,stop);
        return new DomainPaintNetwork.Packet(p.caster(),p.seed(),p.x(),p.y(),p.z(),p.yaw(),p.radius(),p.ageTicks(),p.durationTicks(),p.stop(),d.yellow,d.river,d.portrait);
    }
    private static void stopVfx(Dom d) {
        if(d.visualStopped)return;
        d.visualStopped=true;
        StarryVfxNetwork.Packet stop = packet(d, d.world.m_46467_(), true);
        for (UUID id : d.everWatching) {
            if(!d.yellow)StarryVfxNetwork.queue(d.server,id,stop);
            DomainPaintNetwork.queue(d.server,id,paintPacket(d,d.world.m_46467_(),true));
        }
        d.watching.clear();
        d.everWatching.clear();
    }

    /** Visibility changes do not terminate this seed: returning observers resume the same domain. */
    static void observerLeft(ServerPlayer player) {
        MinecraftServer server = player.m_20194_();
        Map<UUID, Dom> domains = server == null ? null : ACTIVE.get(server);
        if (domains == null) return;
        UUID id = player.m_20148_();
        for (Dom d : domains.values()) if (d.watching.remove(id)) {
            StarryVfxNetwork.withdraw(server, id, d.caster);
            DomainPaintNetwork.withdraw(server,id,d.caster);
        }
    }

    static void abortBlue(ServerPlayer player) {
        Dom d = get(player);
        if (d != null && !d.yellow) end(player, d);
    }

    // ---------------------------------------------------------------- helpers

    static java.util.List<ServerPlayer> matesIn(ServerPlayer caster, Dom d) {
        java.util.ArrayList<ServerPlayer> out = new java.util.ArrayList<ServerPlayer>();
        MinecraftServer server = caster.m_20194_();
        if (server == null || server != d.server) {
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
    static void clear(MinecraftServer server) {
        Map<UUID, Dom> domains = ACTIVE.remove(server);
        if (domains != null) for (Dom d : domains.values()) stopVfx(d);
        StarryVfxNetwork.shutdown(server);
        DomainPaintNetwork.shutdown(server);
    }

    /** 标记数据（留给自检观察）。 */
    public static int markOf(LivingEntity entity) {
        return DlcBuffs.level(entity, VgBuffs.PAINT);
    }
}
