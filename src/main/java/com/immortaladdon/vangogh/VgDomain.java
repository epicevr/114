package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcBuffs;
import com.immortaldlc.core.DlcCombat;
import com.immortaldlc.core.DlcEffects;
import com.immortaldlc.core.Mc;
import com.tearhpi.immortal.attribute.ModAttributes;
import com.tearhpi.immortal.combat.DamageContext;
import com.tearhpi.immortal.combat.DamageElement;
import com.tearhpi.immortal.effect.PlayerDebuffs;
import com.tearhpi.immortal.item.prop.PropRuntime;
import com.tearhpi.immortal.profession.ProfessionCombat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 「星夜 / 向日葵」双形态领域：等级成长脉冲、Boss 颜料侵蚀、领域锁光、引爆延时追击与终笔破画。 */
public final class VgDomain {

    static final class Dom {
        UUID caster;
        MinecraftServer server;
        ServerLevel world;
        ResourceKey<Level> dim;
        long startTick;
        long endTick;
        long extendedTicks;
        long nextVfx;
        long seed;
        float yaw;
        double x, y, z;
        long nextMark;
        long nextHeal;
        long nextGalaxy;
        long nextPurify;
        long nextSmear;
        long nextYellowHeal;
        double radius;
        int level;
        boolean yellow;
        int portrait;
        boolean river, visualStopped;
        final Set<LivingEntity> smeared = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
        final Set<UUID> watching = new HashSet<>();
        final Set<UUID> everWatching = new HashSet<>();
    }

    private static final Map<MinecraftServer, Map<UUID, Dom>> ACTIVE = new ConcurrentHashMap<>();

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

    /** 施法者是否正处于自己的「向日葵」领域内（锁定光态，避免清颜料后被打回暗态）。 */
    public static boolean isYellowLocked(ServerPlayer player) {
        if (player == null || !VgOrderGuard.eventsEnabled()) {
            return false;
        }
        Dom d = get(player);
        return d != null && d.yellow && player.m_9236_() == d.world;
    }

    /** 任意玩家是否正位于携带「群星共绘」团队天赋的星夜/向日葵领域内。 */
    public static boolean inChorusDomain(ServerPlayer player) {
        if (player == null || !VgOrderGuard.eventsEnabled() || !VgOrderGuard.talentsEnabled()) {
            return false;
        }
        MinecraftServer server = player.m_20194_();
        if (server == null) {
            return false;
        }
        for (Dom d : active(player).values()) {
            if (!inside(player, d)) {
                continue;
            }
            ServerPlayer caster = StarryVfxNetwork.find(server, d.caster);
            if (caster != null && VgTalents.hasTeamChorus(caster)) {
                return true;
            }
        }
        return false;
    }

    /** 任意玩家是否正位于携带「罗纳河上的星夜」的蓝调领域内。 */
    public static boolean inStarryRiverDomain(ServerPlayer player) {
        if (player == null || !VgOrderGuard.eventsEnabled() || !VgOrderGuard.talentsEnabled()) {
            return false;
        }
        MinecraftServer server = player.m_20194_();
        if (server == null) {
            return false;
        }
        for (Dom d : active(player).values()) {
            if (d.yellow || !inside(player, d)) {
                continue;
            }
            ServerPlayer caster = StarryVfxNetwork.find(server, d.caster);
            if (caster != null && VgTalents.has(caster, VgTalents.STARRY_RIVER)) {
                return true;
            }
        }
        return false;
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
        if (!VgProf.active(player)) {
            return false;
        }
        UUID id = player.m_20148_();
        MinecraftServer server = player.m_20194_();
        if (server == null) {
            return false;
        }
        if (active(server).containsKey(id)) {
            player.m_5661_(Component.m_237113_("§e星夜领域已在生效中"), true);
            return false;
        }
        int pigment = VgProf.pigment(player);
        boolean yellow = pigment >= VgProf.YELLOW_THRESHOLD;
        int bonus = yellow
                ? Math.min(VgBalance.YELLOW_INFUSION_CAP, pigment / VgBalance.YELLOW_INFUSION_STEP)
                : Math.min(VgBalance.BLUE_INFUSION_CAP, pigment / VgBalance.BLUE_INFUSION_STEP);

        Dom d = new Dom();
        d.caster = id;
        d.server = server;
        d.world = (ServerLevel) player.m_9236_();
        d.dim = player.m_9236_().m_46472_();
        d.level = Math.max(0, level);
        d.yellow = yellow;
        double range = Math.max(0.1, player.m_21133_(ModAttributes.IMMORTAL_PLAYER_SKILL_RANGE.get()));
        double baseRadius = yellow ? VgBalance.YELLOW_DOMAIN_RADIUS : VgBalance.BLUE_DOMAIN_RADIUS;
        int baseSeconds = yellow ? VgBalance.YELLOW_DOMAIN_SECONDS : VgBalance.BLUE_DOMAIN_SECONDS;
        d.radius = (baseRadius * range) + bonus;
        long seconds = baseSeconds + bonus;
        long now = player.m_9236_().m_46467_();
        d.startTick = now;
        d.endTick = now + seconds * 20L;
        d.nextVfx = now + 20L;
        d.seed = java.util.concurrent.ThreadLocalRandom.current().nextLong();
        d.portrait = com.immortaladdon.vangogh.vfx.EasterPortrait.choose(
                java.util.concurrent.ThreadLocalRandom.current().nextInt(10), d.world.m_46461_());
        d.yaw = player.m_146908_();
        d.nextMark = now + 20L;
        d.nextHeal = now;
        d.nextGalaxy = now;
        d.nextPurify = now;
        d.nextSmear = now + 10L;
        d.nextYellowHeal = now;
        // 先注册领域，再清零颜料：这样向日葵领域立刻进入锁光态，HUD 与特效同步保持光态
        active(server).put(id, d);
        VgProf.setPigment(player, 0);
        VgStacks.markCombat(player);
        VgNetwork.sync(player);
        syncVfx(player, d, now);

        double burstRate = VgBalance.initialBurstRate(yellow, d.level);
        pulse(player, d, burstRate, 2, false);
        player.m_5661_(Component.m_237113_(yellow
                ? "§6向日葵升起：盛放光态已锁定。"
                : "§9星夜降临：时间被抽走了。"), true);
        VangoghDLC.LOGGER.info("[Vangogh] 领域开启 player={} yellow={} lv={} r={} dur={}s pigment={}",
                player.m_7755_().getString(), yellow, d.level, (int) d.radius, seconds, pigment);
        return true;
    }

    private static void pulse(ServerPlayer caster, Dom d, double ratio, int marks, boolean pull) {
        boolean upgraded = VgProf.upgraded(caster);
        double duration = upgraded ? VgBalance.PAINT_DURATION_UPGRADED : VgBalance.PAINT_DURATION_BASE;
        int wheat = VgTalents.has(caster, VgTalents.GOLDEN_WHEAT) ? VgStacks.consumeWheatStacks(caster) : 0;
        double wheatFactor = wheat > 0 ? 1.0 + wheat * VgBalance.WHEAT_SKILL_BONUS_PER : 1.0;
        Vec3 center = caster.m_20182_();
        for (LivingEntity enemy : Mc.enemiesIn(caster, d.radius)) {
            VgPassive.runInternal(() -> {
                DamageContext ctx = DlcCombat.skill(caster, enemy, element(d), ratio);
                DlcCombat.label(ctx, d.yellow ? "vangogh:domain_yellow" : "vangogh:domain_blue");
                if (wheatFactor > 1.0) {
                    ctx.multiplyFinalDamage("vangogh:golden_wheat", wheatFactor);
                }
                DlcCombat.hit(ctx);
            });
            if (!enemy.m_6084_()) {
                continue;
            }
            if (marks > 0 && enemy instanceof Mob mob) {
                VgPassive.addPaint(caster, mob, marks, duration, upgraded);
                DlcBuffs.apply(mob, VgBuffs.TIME_STALL, 1.2, 1);
                VgEnemyMarks.applyStall(mob);
            }
            if (pull && !d.yellow && !isBoss(enemy)) {
                Vec3 diff = center.m_82546_(enemy.m_20182_());
                double distSq = diff.m_165924_();
                if (distSq > 9.0) {
                    Vec3 dir = new Vec3(diff.f_82479_, 0.0, diff.f_82481_).m_82541_();
                    enemy.m_5997_(dir.f_82479_ * 0.14, 0.0, dir.f_82481_ * 0.14);
                }
            }
        }
    }

    /** 领域内触发厚涂引爆时的正循环：延长领域 + 落笔追击 + 罗纳河星光追踪。 */
    static void onDetonationInside(ServerPlayer caster, Mob primaryTarget, boolean yellow) {
        Dom d = get(caster);
        if (d == null || !inside(caster, d)) {
            return;
        }
        if (d.extendedTicks < VgBalance.DOMAIN_EXTEND_MAX) {
            long add = Math.min(VgBalance.DOMAIN_EXTEND_PER_DETONATE, VgBalance.DOMAIN_EXTEND_MAX - d.extendedTicks);
            d.endTick += add;
            d.extendedTicks += add;
        }
        // 追加 150% 落笔技能伤
        if (primaryTarget.m_6084_()) {
            VgPassive.runInternal(() -> {
                DamageContext hit = DlcCombat.skill(caster, primaryTarget, element(d), VgBalance.DOMAIN_FOLLOWUP_RATE);
                DlcCombat.label(hit, "vangogh:domain_followup");
                DlcCombat.hit(hit);
            });
        }
        // 罗纳河上的星夜：星夜领域内每次引爆额外降下 3 道星光笔触（每道 180% 暗伤）
        if (!d.yellow && VgTalents.has(caster, VgTalents.STARRY_RIVER)) {
            List<LivingEntity> candidates = new ArrayList<>();
            if (primaryTarget.m_6084_()) {
                candidates.add(primaryTarget);
            }
            for (LivingEntity e : Mc.enemiesIn(caster, d.radius)) {
                if (e != primaryTarget && e.m_6084_()) {
                    candidates.add(e);
                }
            }
            if (!candidates.isEmpty()) {
                for (int i = 0; i < VgBalance.RIVER_STARLIGHT_COUNT; i++) {
                    LivingEntity target = candidates.get(i % candidates.size());
                    if (!target.m_6084_()) {
                        continue;
                    }
                    VgPassive.runInternal(() -> {
                        DamageContext star = DlcCombat.skill(caster, target, DamageElement.DARKNESS,
                                VgBalance.RIVER_STARLIGHT_RATE);
                        DlcCombat.label(star, "vangogh:starry_river_starlight");
                        DlcCombat.hit(star);
                    });
                }
            }
        }
    }

    /** 领域自然结束瞬间：自动执行「终笔破画」按比例引爆范围内所有带色斑的敌人。 */
    private static void closingStroke(ServerPlayer caster, Dom d) {
        if (!caster.m_6084_() || !VgProf.active(caster)) {
            return;
        }
        int cap = VgPassive.cap(caster);
        for (LivingEntity enemy : Mc.enemiesIn(caster, d.radius)) {
            if (!(enemy instanceof Mob mob) || !mob.m_6084_() || !ProfessionCombat.enemy(mob)) {
                continue;
            }
            int marks = DlcBuffs.level(mob, VgBuffs.PAINT);
            if (marks <= 0) {
                continue;
            }
            double ratio = marks >= cap
                    ? VgBalance.DOMAIN_CLOSING_FULL_BONUS
                    : Math.max(0.25, (double) marks / (double) cap);
            VgPassive.detonate(caster, mob, 0, 0, true, ratio, true);
        }
    }

    private static DamageElement element(Dom d) {
        return d.yellow ? DamageElement.LIGHT : DamageElement.DARKNESS;
    }

    /** BOSS 判定：本体 LEADER 级敌人 + 原版两个 BOSS。 */
    static boolean isBoss(LivingEntity enemy) {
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
        if (d == null) {
            return;
        }
        if (!player.m_6084_() || !VgProf.active(player)) {
            end(d, false);
            return;
        }
        if (!player.m_9236_().m_46472_().equals(d.dim)) {
            end(d, false);
            return;
        }
        long now = player.m_9236_().m_46467_();
        if (now >= d.endTick) {
            closingStroke(player, d);
            end(d, true);
            VgNetwork.sync(player);
            return;
        }

        // 每秒领域脉冲：造成等级成长技能直伤 + 叠 2 层色斑（罗纳河蓝域 3 层）+ 蓝域轻牵引
        if (now >= d.nextMark) {
            d.nextMark = now + 20L;
            int marks = 2 + (!d.yellow && VgTalents.has(player, VgTalents.STARRY_RIVER) ? 1 : 0);
            double pulseRate = VgBalance.domainPulseRate(d.yellow, d.level);
            pulse(player, d, pulseRate, marks, !d.yellow);
        }

        // 「涂抹」：每 1.5s 叠 1 层（最高 8 层）；非 Boss -5% 上限并在确定斩杀线抹杀；Boss 改为颜料侵蚀
        if (now >= d.nextSmear) {
            d.nextSmear = now + 30L;
            for (LivingEntity enemy : Mc.enemiesIn(player, d.radius)) {
                int nextLevel = Math.min(VgBuffs.SMEAR.maxLevel(), DlcBuffs.level(enemy, VgBuffs.SMEAR) + 1);
                DlcBuffs.apply(enemy, VgBuffs.SMEAR, 6.0, nextLevel);
                d.smeared.add(enemy);
                VgEnemyMarks.refreshSmear(enemy);
                if (!isBoss(enemy) && enemy.m_6084_() && enemy.m_21233_() > 0.0f) {
                    double hpRatio = enemy.m_21223_() / enemy.m_21233_();
                    if (hpRatio <= VgBalance.smearExecuteThreshold(nextLevel)) {
                        VgPassive.runInternal(() -> DlcCombat.hitSkill(player, enemy, element(d), 9999.0));
                    }
                }
            }
        }

        // 向日葵领域：每秒回 6% 生命上限，过量 50% 转吸收护盾
        if (d.yellow && now >= d.nextYellowHeal) {
            d.nextYellowHeal = now + 20L;
            for (ServerPlayer mate : matesIn(player, d)) {
                VgEvents.healWithOverhealShield(mate, mate.m_21233_() * VgBalance.YELLOW_HEAL_RATIO,
                        VgBalance.ABSORPTION_CAP_RATIO);
            }
        }
        // 星夜领域：每 0.5s 回 2% 生命
        if (!d.yellow && now >= d.nextHeal) {
            d.nextHeal = now + 10L;
            for (ServerPlayer mate : matesIn(player, d)) {
                if (mate.m_21223_() < mate.m_21233_()) {
                    DlcEffects.heal(mate, mate.m_21233_() * VgBalance.BLUE_HEAL_RATIO);
                }
            }
        }
        // 星河：修复叠层速度为每 0.5s +1 层（上限 8 层），自然关域后保留 8s 余韵
        if (!d.yellow && now >= d.nextGalaxy) {
            d.nextGalaxy = now + VgBalance.GALAXY_STEP_TICKS;
            for (ServerPlayer mate : matesIn(player, d)) {
                VgStacks.addGalaxy(mate, d.caster, 1);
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
        end(d, false);
    }

    private static void end(Dom d, boolean naturalEnd) {
        Map<UUID, Dom> domains = ACTIVE.get(d.server);
        if (domains == null || !domains.remove(d.caster, d)) {
            return;
        }
        stopVfx(d);
        if (naturalEnd) {
            VgStacks.releaseGalaxySource(d.server, d.caster);
        } else {
            VgStacks.clearGalaxySource(d.server, d.caster);
        }
        for (LivingEntity mob : d.smeared) {
            boolean anotherSource = false;
            for (Dom other : domains.values()) {
                if (other.smeared.contains(mob)) {
                    anotherSource = true;
                    break;
                }
            }
            if (!anotherSource) {
                VgEnemyMarks.clearSmear(mob);
            }
        }
        d.smeared.clear();
        ServerPlayer caster = StarryVfxNetwork.find(d.server, d.caster);
        if (caster != null) {
            VgNetwork.sync(caster);
        }
    }

    public static void abort(ServerPlayer player) {
        Dom d = get(player);
        if (d != null) {
            end(d, false);
        }
    }

    /** Independent audit: the framework may stop ticking a dead/offline/former profession. */
    static void tickVfx(MinecraftServer server) {
        Map<UUID, Dom> domains = ACTIVE.get(server);
        if (domains != null) {
            for (Dom d : new ArrayList<>(domains.values())) {
                ServerPlayer caster = StarryVfxNetwork.find(server, d.caster);
                long now = d.world.m_46467_();
                if (caster == null || !caster.m_6084_() || caster.m_9236_() != d.world
                        || !VgProf.active(caster)) {
                    end(d, false);
                } else if (now >= d.endTick) {
                    closingStroke(caster, d);
                    end(d, true);
                } else if (now >= d.nextVfx) {
                    d.nextVfx = now + 20L;
                    syncVfx(caster, d, now);
                }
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
        d.river = VgTalents.has(caster, VgTalents.STARRY_RIVER);
        d.x = caster.m_20185_();
        d.y = caster.m_20186_();
        d.z = caster.m_20189_();
        StarryVfxNetwork.Packet state = packet(d, now, false);
        for (ServerPlayer viewer : d.server.m_6846_().m_11314_()) {
            UUID id = viewer.m_20148_();
            double distance = d.watching.contains(id) ? 96.0 : 64.0;
            boolean visible = viewer.m_9236_() == d.world
                    && viewer.m_20275_(d.x, d.y, d.z) <= distance * distance;
            if (visible) {
                d.watching.add(id);
                d.everWatching.add(id);
                if (!d.yellow) {
                    StarryVfxNetwork.queue(d.server, id, state);
                }
                DomainPaintNetwork.queue(d.server, id, paintPacket(d, now, false));
            } else if (d.watching.remove(id)) {
                StarryVfxNetwork.withdraw(d.server, id, d.caster);
                DomainPaintNetwork.withdraw(d.server, id, d.caster);
            }
        }
    }

    private static DomainPaintNetwork.Packet paintPacket(Dom d, long now, boolean stop) {
        var p = packet(d, now, stop);
        return new DomainPaintNetwork.Packet(p.caster(), p.seed(), p.x(), p.y(), p.z(), p.yaw(), p.radius(),
                p.ageTicks(), p.durationTicks(), p.stop(), d.yellow, d.river, d.portrait);
    }

    private static void stopVfx(Dom d) {
        if (d.visualStopped) {
            return;
        }
        d.visualStopped = true;
        StarryVfxNetwork.Packet stop = packet(d, d.world.m_46467_(), true);
        for (UUID id : d.everWatching) {
            if (!d.yellow) {
                StarryVfxNetwork.queue(d.server, id, stop);
            }
            DomainPaintNetwork.queue(d.server, id, paintPacket(d, d.world.m_46467_(), true));
        }
        d.watching.clear();
        d.everWatching.clear();
    }

    /** Visibility changes do not terminate this seed: returning observers resume the same domain. */
    static void observerLeft(ServerPlayer player) {
        MinecraftServer server = player.m_20194_();
        Map<UUID, Dom> domains = server == null ? null : ACTIVE.get(server);
        if (domains == null) {
            return;
        }
        UUID id = player.m_20148_();
        for (Dom d : domains.values()) {
            if (d.watching.remove(id)) {
                StarryVfxNetwork.withdraw(server, id, d.caster);
                DomainPaintNetwork.withdraw(server, id, d.caster);
            }
        }
    }

    static void abortBlue(ServerPlayer player) {
        Dom d = get(player);
        if (d != null && !d.yellow) {
            end(d, false);
        }
    }

    // ---------------------------------------------------------------- helpers

    static List<ServerPlayer> matesIn(ServerPlayer caster, Dom d) {
        ArrayList<ServerPlayer> out = new ArrayList<>();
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

    static void clear(MinecraftServer server) {
        Map<UUID, Dom> domains = ACTIVE.get(server);
        if (domains != null) {
            for (Dom d : new ArrayList<>(domains.values())) {
                end(d, false);
            }
        }
        ACTIVE.remove(server);
        StarryVfxNetwork.shutdown(server);
        DomainPaintNetwork.shutdown(server);
    }

    /** 标记数据（留给自检观察）。 */
    public static int markOf(LivingEntity entity) {
        return DlcBuffs.level(entity, VgBuffs.PAINT);
    }
}
