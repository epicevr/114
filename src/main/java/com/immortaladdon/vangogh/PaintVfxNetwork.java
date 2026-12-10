package com.immortaladdon.vangogh;

import com.immortaldlc.core.DlcBuffs;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Optional presentation only. Actual DlcBuffs levels remain the sole mark source of truth. */
public final class PaintVfxNetwork {
    private static final int MARK = 0, DETONATE = 1, PORTRAIT = 2, CAFE = 3;
    private static final int MAX_TRACKED = 256, MAX_QUEUED = 4096, PACKETS_PER_TICK = 96;
    private static final String VERSION = "1";
    private static final Map<MinecraftServer, State> SERVERS = new ConcurrentHashMap<>();
    private static final Field CONNECTION = connectionField();
    private static final Method CONNECTION_GETTER = connectionGetter();
    private static SimpleChannel channel;
    private PaintVfxNetwork() { }

    public static void register() {
        if (channel != null) return;
        channel = NetworkRegistry.newSimpleChannel(new ResourceLocation("vangogh", "paint_vfx"),
                () -> VERSION, PaintVfxNetwork::compatible, PaintVfxNetwork::compatible);
        channel.registerMessage(0, Packet.class, Packet::encode, Packet::decode, (p, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientReceiver.receive(p)));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    private static boolean compatible(String v) { return NetworkRegistry.acceptMissingOr(VERSION).test(v); }

    /** Call immediately after any existing PAINT write. This method never applies a buff. */
    public static void mark(ServerPlayer owner, LivingEntity target) {
        MinecraftServer server = owner.m_20194_();
        if (server == null || target == null || owner.m_9236_() != target.m_9236_()) return;
        State state = SERVERS.computeIfAbsent(server, ignored -> new State());
        Track previous = state.marks.get(target.m_20148_());
        Track track = previous != null && previous.target == target ? previous : new Track(owner.m_20148_(), target);
        track.owner = owner.m_20148_();
        state.marks.put(target.m_20148_(), track);
        while (state.marks.size() > MAX_TRACKED) {
            Track evicted = state.marks.remove(state.marks.keySet().iterator().next());
            stop(server, state, evicted);
        }
        syncMark(server, state, track, owner);
    }

    public static void detonate(ServerPlayer owner, LivingEntity target, boolean yellow, double radius) {
        MinecraftServer server = owner.m_20194_();
        if (server == null) return;
        State state = SERVERS.computeIfAbsent(server, ignored -> new State());
        Track removed = state.marks.remove(target.m_20148_());
        if (removed != null) stop(server, state, removed);
        broadcast(server, state, owner, target, DETONATE, yellow, (float) Math.max(1, Math.min(6, radius)), 32);
    }
    public static void portrait(ServerPlayer player) { effect(player, PORTRAIT, 160); }
    public static void cafe(ServerPlayer player) { effect(player, CAFE, 60); }
    private static void effect(ServerPlayer player, int kind, int life) {
        MinecraftServer server = player.m_20194_();
        if (server != null) broadcast(server, SERVERS.computeIfAbsent(server, ignored -> new State()), player, player, kind, true, 1, life);
    }

    public static void tick(MinecraftServer server) {
        State state = SERVERS.get(server);
        if (state == null) return;
        if (server.m_129921_() % 5 == 0) {
            Iterator<Track> it = state.marks.values().iterator();
            while (it.hasNext()) {
                Track t = it.next(); ServerPlayer owner = server.m_6846_().m_11259_(t.owner);
                if (owner == null || !owner.m_6084_() || !t.target.m_6084_() || t.target.m_9236_() != owner.m_9236_()
                        || DlcBuffs.level(t.target, VgBuffs.PAINT) <= 0) { it.remove(); stop(server, state, t); }
                else syncMark(server, state, t, owner);
            }
        }
        flush(server, state);
        if (state.marks.isEmpty() && state.pending.isEmpty()) SERVERS.remove(server, state);
    }
    private static void syncMark(MinecraftServer server, State state, Track t, ServerPlayer owner) {
        int actual = DlcBuffs.level(t.target, VgBuffs.PAINT);
        Packet p = packet(owner, t.target, MARK, VgProf.yellow(owner), actual, VgPassive.cap(owner), 1, 35);
        Set<UUID> present = new HashSet<>();
        for (ServerPlayer viewer : server.m_6846_().m_11314_()) {
            UUID id = viewer.m_20148_();
            if (viewer.m_9236_() == t.target.m_9236_() && viewer.m_20275_(p.x, p.y, p.z) <= 48 * 48 && supports(viewer)) {
                present.add(id); queue(server, state, viewer, p);
            } else if (t.viewers.contains(id)) queue(server, state, viewer, p.withLayers(0));
        }
        t.viewers.clear(); t.viewers.addAll(present);
    }
    private static void stop(MinecraftServer server, State state, Track t) {
        for (UUID id : t.viewers) {
            ServerPlayer viewer = server.m_6846_().m_11259_(id);
            if (viewer != null) queue(server, state, viewer, new Packet(MARK, t.target.m_20148_(), t.target.m_19879_(), t.owner,
                    false, 0, 8, t.target.m_20185_(), t.target.m_20186_(), t.target.m_20189_(), 0, 0, 0, 1, 1, 0, 0));
        }
        t.viewers.clear();
    }
    private static void broadcast(MinecraftServer server, State state, ServerPlayer owner, LivingEntity target, int kind,
            boolean yellow, float radius, int life) {
        Packet p = packet(owner, target, kind, yellow, 0, VgPassive.cap(owner), radius, life);
        for (ServerPlayer viewer : server.m_6846_().m_11314_())
            if (viewer.m_9236_() == target.m_9236_() && viewer.m_20275_(p.x, p.y, p.z) <= 64 * 64) queue(server, state, viewer, p);
    }
    private static Packet packet(ServerPlayer owner, LivingEntity target, int kind, boolean yellow, int layers, int cap, float radius, int life) {
        long seed = target.m_20148_().getLeastSignificantBits();
        if (kind != MARK) seed ^= target.m_9236_().m_46467_() * 0x9E3779B97F4A7C15L;
        return new Packet(kind, target.m_20148_(), target.m_19879_(), owner.m_20148_(), yellow,
                Math.max(0, Math.min(14, layers)), cap, target.m_20185_(), target.m_20186_(), target.m_20189_(),
                owner.m_20185_(), owner.m_20186_(), owner.m_20189_(), radius, life, seed, 0);
    }
    private static void queue(MinecraftServer server, State state, ServerPlayer viewer, Packet p) {
        if (channel == null || !supports(viewer)) return;
        state.pending.put(new Delivery(viewer.m_20148_(), p.target, p.kind), new Queued(p, server.m_129921_()));
        while (state.pending.size() > MAX_QUEUED) state.pending.remove(state.pending.keySet().iterator().next());
    }
    private static void flush(MinecraftServer server, State state) {
        int sent = 0;
        Iterator<Map.Entry<Delivery, Queued>> it = state.pending.entrySet().iterator();
        while (it.hasNext() && sent < PACKETS_PER_TICK) {
            var entry = it.next(); it.remove();
            ServerPlayer viewer = server.m_6846_().m_11259_(entry.getKey().viewer);
            if (viewer == null || !supports(viewer)) continue;
            Packet p = entry.getValue().packet;
            int age = p.kind == MARK ? 0 : Math.max(0, server.m_129921_() - entry.getValue().tick);
            if (age >= p.life) continue;
            Packet outgoing = p.withAge(age);
            channel.send(PacketDistributor.PLAYER.with(() -> viewer), outgoing); sent++;
        }
    }

    /** Drop references on disconnect/dimension/death. Remaining observers get explicit mark removal. */
    public static void playerLeft(ServerPlayer player) {
        MinecraftServer server = player.m_20194_(); State state = server == null ? null : SERVERS.get(server);
        if (state == null) return;
        UUID id = player.m_20148_();
        state.pending.keySet().removeIf(key -> key.viewer.equals(id));
        Iterator<Track> it = state.marks.values().iterator();
        while (it.hasNext()) { Track t = it.next(); t.viewers.remove(id); if (t.owner.equals(id)) { it.remove(); stop(server, state, t); } }
    }
    public static void clear(MinecraftServer server) { SERVERS.remove(server); }

    /** Stop already displayed paint marks while the connection is still live. */
    static void suspend(MinecraftServer server) {
        State state = SERVERS.get(server);
        if (state == null) return;
        state.pending.clear();
        for (Track track : state.marks.values()) stop(server, state, track);
        state.marks.clear();
    }
    private static Field connectionField() {
        for (String name : new String[]{"f_9742_", "connection"}) {
            try { Field f = ServerGamePacketListenerImpl.class.getDeclaredField(name); f.setAccessible(true); return f; }
            catch (ReflectiveOperationException | RuntimeException ignored) { }
        }
        return null;
    }
    private static Method connectionGetter() {
        try { return ServerGamePacketListenerImpl.class.getMethod("getConnection"); }
        catch (ReflectiveOperationException | RuntimeException ignored) { return null; }
    }
    private static boolean supports(ServerPlayer viewer) {
        if (channel == null || viewer.f_8906_ == null) return false;
        try {
            Connection connection = CONNECTION_GETTER != null ? (Connection) CONNECTION_GETTER.invoke(viewer.f_8906_)
                    : CONNECTION != null ? (Connection) CONNECTION.get(viewer.f_8906_) : null;
            return connection != null && channel.isRemotePresent(connection);
        } catch (ReflectiveOperationException | RuntimeException ignored) { return false; }
    }
    private static final class State {
        final LinkedHashMap<UUID, Track> marks = new LinkedHashMap<>();
        final LinkedHashMap<Delivery, Queued> pending = new LinkedHashMap<>();
    }
    private static final class Track {
        UUID owner; final LivingEntity target; final Set<UUID> viewers = new HashSet<>();
        Track(UUID owner, LivingEntity target) { this.owner = owner; this.target = target; }
    }
    private record Delivery(UUID viewer, UUID target, int kind) { }
    private record Queued(Packet packet, int tick) { }
    public record Packet(int kind, UUID target, int entityId, UUID owner, boolean yellow, int layers, int cap,
            double x, double y, double z, double ownerX, double ownerY, double ownerZ,
            float radius, int life, long seed, int age) {
        public Packet {
            if (kind < 0 || kind > 3 || target == null || owner == null || layers < 0 || layers > 14
                    || cap < 1 || cap > 14 || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || !Double.isFinite(ownerX) || !Double.isFinite(ownerY) || !Double.isFinite(ownerZ)
                    || !Float.isFinite(radius) || radius <= 0 || radius > 6 || life < 1 || life > 200
                    || age < 0 || age >= life) throw new IllegalArgumentException("Invalid paint VFX packet");
        }
        Packet withLayers(int value) { return new Packet(kind, target, entityId, owner, yellow, value, cap, x, y, z, ownerX, ownerY, ownerZ, radius, life, seed, age); }
        Packet withAge(int value) { return new Packet(kind, target, entityId, owner, yellow, layers, cap, x, y, z, ownerX, ownerY, ownerZ, radius, life, seed, value); }
        private static void encode(Packet p, FriendlyByteBuf b) {
            b.writeByte(p.kind); b.m_130077_(p.target); b.m_130130_(p.entityId); b.m_130077_(p.owner);
            b.writeBoolean(p.yellow); b.writeByte(p.layers); b.writeByte(p.cap);
            b.writeDouble(p.x); b.writeDouble(p.y); b.writeDouble(p.z); b.writeDouble(p.ownerX); b.writeDouble(p.ownerY); b.writeDouble(p.ownerZ);
            b.writeFloat(p.radius); b.m_130130_(p.life); b.writeLong(p.seed); b.m_130130_(p.age);
        }
        private static Packet decode(FriendlyByteBuf b) {
            return new Packet(b.readUnsignedByte(), b.m_130259_(), b.m_130242_(), b.m_130259_(), b.readBoolean(), b.readUnsignedByte(), b.readUnsignedByte(),
                    b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.m_130242_(), b.readLong(), b.m_130242_());
        }
    }
    private static final class ClientReceiver {
        static void receive(Packet p) {
            com.immortaladdon.vangogh.client.vfx.PaintCombatRenderer.receive(p.kind, p.target, p.entityId, p.owner, p.yellow, p.layers, p.cap,
                    p.x, p.y, p.z, p.ownerX, p.ownerY, p.ownerZ, p.radius, p.life, p.seed, p.age);
        }
    }
}
