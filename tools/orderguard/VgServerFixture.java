package com.immortaladdon.vangogh;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraftforge.event.TickEvent;
import sun.misc.Unsafe;

/** Offline server shell. The released mods use real DimensionDataStorage in a temporary folder. */
final class VgServerFixture {
    final MinecraftServer server;
    final ServerLevel level;
    final DimensionDataStorage storage;
    long dayTime;

    VgServerFixture(Path dataDirectory) throws Exception {
        Files.createDirectories(dataDirectory);
        SharedConstants.m_142977_();
        Bootstrap.m_135870_();
        server = allocate(DedicatedServer.class);
        level = allocate(ServerLevel.class);
        dimension(Level.f_46428_);
        set(ServerLevel.class, level, "f_8548_", server);
        storage = new DimensionDataStorage(dataDirectory.toFile(), DataFixers.m_14512_());
        ServerChunkCache chunks = allocate(ServerChunkCache.class);
        set(ServerChunkCache.class, chunks, "f_8333_", storage);
        set(ServerLevel.class, level, "f_8547_", chunks);
        var writable = Proxy.newProxyInstance(WritableLevelData.class.getClassLoader(), new Class<?>[]{WritableLevelData.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "m_6793_" -> 100L;
                    case "m_6792_" -> dayTime;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        set(Level.class, level, "f_46442_", writable);
        var players = allocate(DedicatedPlayerList.class);
        set(PlayerList.class, players, "f_11196_", List.of());
        set(MinecraftServer.class, server, "f_129763_", players);
        set(MinecraftServer.class, server, "f_129762_", Map.of(Level.f_46428_, level));
        set(MinecraftServer.class, server, "f_129725_", Thread.currentThread());
    }

    void dimension(ResourceKey<Level> dimension) throws Exception {
        set(Level.class, level, "f_46421_", dimension);
    }

    void tickCount(int ticks) throws Exception {
        set(MinecraftServer.class, server, "f_129766_", ticks);
    }

    ServerPlayer player(UUID id) throws Exception {
        var player = allocate(ServerPlayer.class);
        set(Entity.class, player, "f_19820_", id);
        set(Entity.class, player, "f_19853_", level);
        set(ServerPlayer.class, player, "f_8924_", server);
        return player;
    }

    VgDomain.Dom seedDomain(boolean yellow) throws Exception {
        var domain = new VgDomain.Dom();
        domain.server = server;
        domain.world = level;
        domain.caster = UUID.randomUUID();
        domain.radius = 12;
        domain.startTick = 90;
        domain.endTick = 300;
        domain.yellow = yellow;
        var field = VgDomain.class.getDeclaredField("ACTIVE");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var domains = (Map<MinecraftServer, Map<UUID, VgDomain.Dom>>) field.get(null);
        domains.computeIfAbsent(server, key -> new ConcurrentHashMap<>()).put(domain.caster, domain);
        return domain;
    }

    void applySwitches() throws Exception {
        var apply = VgEvents.class.getDeclaredMethod("applySwitches", MinecraftServer.class);
        apply.setAccessible(true);
        apply.invoke(null, server);
    }

    void tick() {
        VgEvents.onServerTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END, () -> true, server));
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        var field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
    }

    private static void set(Class<?> owner, Object object, String field, Object value) throws Exception {
        var member = owner.getDeclaredField(field);
        member.setAccessible(true);
        member.set(object, value);
    }
}
