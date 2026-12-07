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

/** Optional additive presentation channel; existing main/starry_vfx protocol bytes are untouched. */
public final class DomainPaintNetwork {
    private static final String VERSION = "2";
    private static final int MAX_PENDING=4096;
    private static final int PACKETS_PER_SERVER_TICK = 128;
    // All access is on the logical server thread. A newer state replaces queued old state.
    private static final Map<MinecraftServer, LinkedHashMap<Delivery, Queued>> PENDING = new ConcurrentHashMap<>();
    private static SimpleChannel channel;

    private DomainPaintNetwork() { }

    public static void register() {
        if (channel != null) return;
        channel = NetworkRegistry.newSimpleChannel(new ResourceLocation("vangogh", "domain_paint"),
                () -> VERSION, DomainPaintNetwork::compatible, DomainPaintNetwork::compatible);
        channel.registerMessage(0, Packet.class, Packet::encode, Packet::decode, (packet, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> ClientReceiver.receive(packet)));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static void queue(MinecraftServer server, UUID viewer, Packet packet) {
        if (channel == null) return;
        var queue=PENDING.computeIfAbsent(server, ignored -> new LinkedHashMap<>());
        queue.put(new Delivery(viewer, packet.caster), new Queued(packet, server.m_129921_()));
        while(queue.size()>MAX_PENDING) queue.remove(queue.keySet().iterator().next());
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
                if (viewer == null || !supports(viewer)) continue;
                if (!packet.stop) {
                    int waited = Math.max(0, server.m_129921_() - entry.getValue().serverTick);
                    int age = (int) Math.min(packet.durationTicks, (long) packet.ageTicks + waited);
                    packet = new Packet(packet.caster, packet.seed, packet.x, packet.y, packet.z,
                            packet.yaw, packet.radius, age, packet.durationTicks, false, packet.yellow, packet.river, packet.portrait);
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

    private static boolean compatible(String v) { return NetworkRegistry.acceptMissingOr(VERSION).test(v); }
    private static final java.lang.reflect.Method CONNECTION_METHOD=connectionMethod();
    private static final java.lang.reflect.Field CONNECTION_FIELD=connectionField();
    private static java.lang.reflect.Method connectionMethod() {
        try {return net.minecraft.server.network.ServerGamePacketListenerImpl.class.getMethod("getConnection");}
        catch(ReflectiveOperationException e){return null;}
    }
    private static java.lang.reflect.Field connectionField() {
        for(String name:new String[]{"f_9742_","connection"})try {
            var field=net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredField(name);
            field.setAccessible(true);return field;
        } catch(ReflectiveOperationException | RuntimeException ignored){}
        return null;
    }
    private static boolean supports(ServerPlayer viewer) {
        if(viewer.f_8906_==null)return false;
        try {
            Object c=CONNECTION_METHOD!=null?CONNECTION_METHOD.invoke(viewer.f_8906_):CONNECTION_FIELD!=null?CONNECTION_FIELD.get(viewer.f_8906_):null;
            return c instanceof net.minecraft.network.Connection connection && channel.isRemotePresent(connection);
        } catch(ReflectiveOperationException | RuntimeException ignored){return false;}
    }
    private record Delivery(UUID viewer, UUID caster) { }
    private record Queued(Packet packet, int serverTick) { }

    public record Packet(UUID caster, long seed, double x, double y, double z, float yaw,
                         float radius, int ageTicks, int durationTicks, boolean stop, boolean yellow, boolean river, int portrait) {
        /** Existing local callers default to the ordinary sky, without a forced easter egg. */
        public Packet(UUID caster, long seed, double x, double y, double z, float yaw,
                      float radius, int ageTicks, int durationTicks, boolean stop, boolean yellow, boolean river) {
            this(caster,seed,x,y,z,yaw,radius,ageTicks,durationTicks,stop,yellow,river,0);
        }
        public Packet {
            java.util.Objects.requireNonNull(caster, "caster");
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || !Float.isFinite(yaw) || !Float.isFinite(radius) || radius <= 0.0f
                    || durationTicks <= 0 || ageTicks < 0 || ageTicks > durationTicks
                    || !com.immortaladdon.vangogh.vfx.EasterPortrait.valid(portrait)) {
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
            buf.writeBoolean(p.yellow);buf.writeBoolean(p.river);
            buf.writeByte(p.portrait);
        }

        private static Packet decode(FriendlyByteBuf buf) {
            return new Packet(buf.m_130259_(), buf.readLong(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.m_130242_(),
                    buf.m_130242_(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readUnsignedByte());
        }
    }

    // This class is resolved only inside DistExecutor's CLIENT branch, never during server setup.
    private static final class ClientReceiver {
        private static void receive(Packet p) {
            com.immortaladdon.vangogh.client.vfx.StarryRenderer.receive(p.caster, p.seed, p.x, p.y,
                    p.z, p.yaw, p.radius, p.ageTicks, p.durationTicks, p.stop, p.yellow, p.river, p.portrait);
        }
    }
}
