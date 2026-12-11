package com.immortaladdon.vangogh;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** 颜料与色调同步：服务端 → 自己客户端（自绘 HUD 用）。 */
public final class VgNetwork {

    private static final String VERSION = "3";
    private static SimpleChannel CHANNEL;

    private static volatile int cachedValue;
    private static volatile int cachedMax = VgProf.PIGMENT_BASE_MAX;
    private static volatile boolean cachedActive;
    private static volatile int cachedWarmth;
    private static volatile int cachedGalaxy;
    private static volatile boolean cachedYellow;

    private VgNetwork() {
    }

    public static void register() {
        CHANNEL = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(VangoghDLC.MODID, "main"),
                () -> VERSION, VERSION::equals, VERSION::equals);
        CHANNEL.registerMessage(0, PigmentPacket.class,
                (msg, buf) -> {
                    buf.m_130130_(msg.value);
                    buf.m_130130_(msg.max);
                    buf.writeBoolean(msg.active);
                    buf.m_130130_(msg.warmth);
                    buf.m_130130_(msg.galaxy);
                    buf.writeBoolean(msg.yellow);
                },
                buf -> new PigmentPacket(buf.m_130242_(), buf.m_130242_(), buf.readBoolean(),
                        buf.m_130242_(), buf.m_130242_(), buf.readBoolean()),
                (msg, supplier) -> {
                    cachedValue = msg.value;
                    cachedMax = msg.max;
                    cachedActive = msg.active;
                    cachedWarmth = msg.warmth;
                    cachedGalaxy = msg.galaxy;
                    cachedYellow = msg.yellow;
                    supplier.get().setPacketHandled(true);
                },
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sync(ServerPlayer player) {
        if (CHANNEL == null || player == null || player.f_8906_ == null) {
            return;
        }
        int value = VgProf.pigment(player);
        int max = VgProf.pigmentMax(player);
        boolean active = VgProf.active(player);
        boolean yellow = active && VgProf.yellow(player);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                new PigmentPacket(value, max, active, VgStacks.warmth(player), VgStacks.galaxy(player), yellow));
    }

    public static int value() {
        return cachedValue;
    }

    public static int max() {
        return Math.max(1, cachedMax);
    }

    public static boolean active() {
        return cachedActive;
    }

    public static boolean yellow() {
        return cachedYellow;
    }

    /** 暖意层数（左下角 HUD 用）。 */
    public static int warmth() {
        return cachedWarmth;
    }

    /** 星河层数（左下角 HUD 用）。 */
    public static int galaxy() {
        return cachedGalaxy;
    }

    public static final class PigmentPacket {
        public final int value;
        public final int max;
        public final boolean active;
        public final int warmth;
        public final int galaxy;
        public final boolean yellow;

        public PigmentPacket(int value, int max, boolean active, int warmth, int galaxy, boolean yellow) {
            this.value = value;
            this.max = max;
            this.active = active;
            this.warmth = warmth;
            this.galaxy = galaxy;
            this.yellow = yellow;
        }
    }
}
