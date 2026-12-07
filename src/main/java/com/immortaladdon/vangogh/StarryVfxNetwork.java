package com.immortaladdon.vangogh;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Independent, server-authoritative presentation channel; no gameplay messages. */
public final class StarryVfxNetwork {
    private static final String VERSION = "1";
    private static final int PACKETS_PER_SERVER_TICK = 128;
    // All access is on the logical server thread. A newer state replaces queued old state.
    private static final Map<MinecraftServer, LinkedHashMap<Delivery, Queued>> PENDING = new ConcurrentHashMap<>();
    private static SimpleChannel channel;

    private StarryVfxNetwork() { }

    public static void register() {
        if (channel != null) return;
        channel = NetworkRegistry.newSimpleChannel(new ResourceLocation("vangogh", "starry_vfx"),
                () -> VERSION, VERSION::equals, VERSION::equals);
        channel.registerMessage(0, Packet.class, Packet::encode, Packet::decode, (packet, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientReceiver.receive(packet)));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static void queue(MinecraftServer server, UUID viewer, Packet packet) {
        if (channel == null) return;
        PENDING.computeIfAbsent(server, ignored -> new LinkedHashMap<>())
                .put(new Delivery(viewer, packet.caster), new Queued(packet, server.m_129921_()));
    }

    /** A visibility exit is reversible; cancel stale queued state without a terminal tombstone. */
    static void withdraw(MinecraftServer server, UUID viewer, UUID caster) {
        var queue = PENDING.get(server);
        if (queue == null) return;
        Delivery key = new Delivery(viewer, caster);
        Queued pending = queue.get(key);
        if (pending != null && !pending.packet.stop) queue.remove(key);
        if (queue.isEmpty()) PENDING.remove(server);
    }

    /** Stop messages take priority. Coalescing prevents a slow recipient accumulating old frames. */
    static void flush(MinecraftServer server) {
        var queue = PENDING.get(server);
        if (queue == null) return;
        int sent = 0;
        for (int pass = 0; pass < 2; pass++) {
            Iterator<Map.Entry<Delivery, Queued>> it = queue.entrySet().iterator();
            while (it.hasNext() && sent < PACKETS_PER_SERVER_TICK) {
                var entry = it.next();
                Packet packet = entry.getValue().packet;
                if (packet.stop != (pass == 0)) continue;
                ServerPlayer viewer = find(server, entry.getKey().viewer);
                it.remove();
                if (viewer == null) continue;
                if (!packet.stop) {
                    int waited = Math.max(0, server.m_129921_() - entry.getValue().serverTick);
                    int age = (int) Math.min(packet.durationTicks, (long) packet.ageTicks + waited);
                    packet = new Packet(packet.caster, packet.seed, packet.x, packet.y, packet.z,
                            packet.yaw, packet.radius, age, packet.durationTicks, false);
                }
                channel.send(PacketDistributor.PLAYER.with(() -> viewer), packet);
                sent++;
            }
        }
        if (queue.isEmpty()) PENDING.remove(server);
    }

    /** Terminal delivery has no following server ticks: drain every final stop before disconnect. */
    static void shutdown(MinecraftServer server) {
        try {
            while (PENDING.containsKey(server)) flush(server);
        } finally {
            PENDING.remove(server);
        }
    }

    static ServerPlayer find(MinecraftServer server, UUID id) {
        return server.m_6846_().m_11259_(id);
    }

    private record Delivery(UUID viewer, UUID caster) { }
    private record Queued(Packet packet, int serverTick) { }

    public record Packet(UUID caster, long seed, double x, double y, double z, float yaw,
                         float radius, int ageTicks, int durationTicks, boolean stop) {
        public Packet {
            java.util.Objects.requireNonNull(caster, "caster");
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || !Float.isFinite(yaw) || !Float.isFinite(radius) || radius <= 0.0f
                    || durationTicks <= 0 || ageTicks < 0 || ageTicks > durationTicks) {
                throw new IllegalArgumentException("Invalid starry VFX state");
            }
        }

        private static void encode(Packet p, FriendlyByteBuf buf) {
            buf.m_130077_(p.caster);
            buf.writeLong(p.seed);
            buf.writeDouble(p.x);
            buf.writeDouble(p.y);
            buf.writeDouble(p.z);
            buf.writeFloat(p.yaw);
            buf.writeFloat(p.radius);
            buf.m_130130_(p.ageTicks);
            buf.m_130130_(p.durationTicks);
            buf.writeBoolean(p.stop);
        }

        private static Packet decode(FriendlyByteBuf buf) {
            return new Packet(buf.m_130259_(), buf.readLong(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.m_130242_(),
                    buf.m_130242_(), buf.readBoolean());
        }
    }

    // This class is resolved only inside DistExecutor's CLIENT branch, never during server setup.
    private static final class ClientReceiver {
        private static void receive(Packet p) {
            com.immortaladdon.vangogh.client.vfx.StarryRenderer.receive(p.caster, p.seed, p.x, p.y,
                    p.z, p.yaw, p.radius, p.ageTicks, p.durationTicks, p.stop);
        }
    }
}
