import io.netty.buffer.Unpooled;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/** Real production codec checks. Run with the full build's actual dependency classpath. */
public final class StarryNetworkChecks {
    private static int checks;
    private static Constructor<?> constructor;
    private static Method encode, decode;

    private static void check(boolean success, String message) {
        checks++;
        if (!success) throw new AssertionError(message);
    }

    private static Object packet(UUID caster, long seed, double x, double y, double z,
                                 float yaw, float radius, int age, int duration, boolean stop) throws Exception {
        return constructor.newInstance(caster, seed, x, y, z, yaw, radius, age, duration, stop);
    }

    private static FriendlyByteBuf buffer() { return new FriendlyByteBuf(Unpooled.buffer()); }

    private static void roundTrip(Object packet) throws Exception {
        FriendlyByteBuf buf = buffer();
        try {
            encode.invoke(null, packet, buf);
            int bytes = buf.readableBytes();
            check(bytes >= 59 && bytes <= 67, "payload length " + bytes);
            Object decoded = decode.invoke(null, buf);
            check(packet.equals(decoded), "real FriendlyByteBuf round trip mismatch");
            check(!buf.isReadable(), "unexpected trailing bytes");
        } finally { buf.release(); }
    }

    private static void rejectedWire(double x, double y, double z, float yaw, float radius,
                                     int age, int duration) throws Exception {
        FriendlyByteBuf buf = buffer();
        try {
            // Raw hostile wire data bypasses the validating Packet constructor.
            buf.m_130077_(new UUID(0, 1)); buf.writeLong(42);
            buf.writeDouble(x); buf.writeDouble(y); buf.writeDouble(z);
            buf.writeFloat(yaw); buf.writeFloat(radius);
            buf.m_130130_(age); buf.m_130130_(duration); buf.writeBoolean(false);
            try {
                decode.invoke(null, buf);
                throw new AssertionError("invalid wire state was accepted");
            } catch (InvocationTargetException expected) {
                check(expected.getCause() instanceof IllegalArgumentException,
                        "wrong validation failure: " + expected.getCause());
            }
        } finally { buf.release(); }
    }

    private static void malformed(byte[] data) throws Exception {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        try {
            try {
                decode.invoke(null, buf);
                throw new AssertionError("malformed packet accepted");
            } catch (InvocationTargetException expected) {
                check(expected.getCause() instanceof RuntimeException,
                        "malformed buffer did not fail through real codec");
            }
        } finally { buf.release(); }
    }

    /** Only the production network family is child-loaded; every client class is forbidden. */
    private static final class ServerBoundaryLoader extends URLClassLoader {
        final List<String> networkLoads = new ArrayList<>();
        int clientAttempts;
        ServerBoundaryLoader(Path classes) throws Exception {
            super(new URL[]{classes.toUri().toURL()}, StarryNetworkChecks.class.getClassLoader());
        }
        @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                if (name.startsWith("com.immortaladdon.vangogh.client.") || name.startsWith("net.minecraft.client.")) {
                    clientAttempts++;
                    throw new ClassNotFoundException("client class prohibited by server boundary: " + name);
                }
                if (!name.startsWith("com.immortaladdon.vangogh.StarryVfxNetwork")) {
                    return super.loadClass(name, resolve);
                }
                Class<?> found = findLoadedClass(name);
                if (found == null) { found = findClass(name); networkLoads.add(name); }
                if (resolve) resolveClass(found);
                return found;
            }
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("usage: StarryNetworkChecks <full-build/classes>");
        try (ServerBoundaryLoader loader = new ServerBoundaryLoader(Path.of(args[0]))) {
            String outerName = "com.immortaladdon.vangogh.StarryVfxNetwork";
            Class<?> outer = Class.forName(outerName, true, loader);
            check(outer.getClassLoader() == loader, "outer class must use rejecting test loader");
            outer.getDeclaredMethods(); // Resolve public/server API signatures without invoking Forge setup.
            Class<?> packetClass = Class.forName(outerName + "$Packet", true, loader);
            constructor = packetClass.getConstructor(UUID.class, long.class, double.class, double.class,
                    double.class, float.class, float.class, int.class, int.class, boolean.class);
            encode = packetClass.getDeclaredMethod("encode", packetClass, FriendlyByteBuf.class);
            decode = packetClass.getDeclaredMethod("decode", FriendlyByteBuf.class);
            encode.setAccessible(true); decode.setAccessible(true);

            UUID id = new UUID(Long.MIN_VALUE, Long.MAX_VALUE);
            roundTrip(packet(id, Long.MIN_VALUE, -29999999.75, -64.0, -0.0, -179.99f, 12f, 0, 240, false));
            roundTrip(packet(id, Long.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, Double.MIN_VALUE,
                    Float.MAX_VALUE, Float.MIN_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, true));
            roundTrip(packet(new UUID(0, 0), 0, 0, 0, 0, 0, 1, 0, 1, true));
            Random random = new Random(0x535441525259L);
            for (int i = 0; i < 512; i++) {
                int duration = 1 + random.nextInt(Integer.MAX_VALUE - 1);
                int age = random.nextInt(duration + 1);
                roundTrip(packet(new UUID(random.nextLong(), random.nextLong()), random.nextLong(),
                        random.nextDouble() * -3.0e7, random.nextDouble() * 640 - 64,
                        random.nextDouble() * 6.0e7 - 3.0e7, random.nextFloat() * 720 - 360,
                        random.nextFloat() * 80 + .01f, age, duration, (i & 1) != 0));
            }

            for (double bad : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
                rejectedWire(bad, 0, 0, 0, 12, 0, 240);
                rejectedWire(0, bad, 0, 0, 12, 0, 240);
                rejectedWire(0, 0, bad, 0, 12, 0, 240);
            }
            for (float bad : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
                rejectedWire(0, 0, 0, bad, 12, 0, 240);
                rejectedWire(0, 0, 0, 0, bad, 0, 240);
            }
            rejectedWire(0, 0, 0, 0, 0, 0, 240);
            rejectedWire(0, 0, 0, 0, -12, 0, 240);
            rejectedWire(0, 0, 0, 0, 12, -1, 240);
            rejectedWire(0, 0, 0, 0, 12, 241, 240);
            rejectedWire(0, 0, 0, 0, 12, 0, 0);
            rejectedWire(0, 0, 0, 0, 12, 0, -1);
            try { packet(null, 0, 0, 0, 0, 0, 12, 0, 240, false); throw new AssertionError("null caster accepted"); }
            catch (InvocationTargetException expected) { check(expected.getCause() instanceof NullPointerException, "null caster"); }

            byte[] valid;
            FriendlyByteBuf buf = buffer();
            try {
                encode.invoke(null, packet(id, 42, -1, -2, -3, 90, 12, 160, 240, true), buf);
                valid = new byte[buf.readableBytes()]; buf.readBytes(valid);
            } finally { buf.release(); }
            for (int length = 0; length < valid.length; length++) malformed(java.util.Arrays.copyOf(valid, length));
            byte[] overlongVarInt = java.util.Arrays.copyOf(valid, 64);
            java.util.Arrays.fill(overlongVarInt, 56, 62, (byte) 0x80);
            malformed(overlongVarInt);

            check(loader.clientAttempts == 0, "server outer class/codec attempted a client class load");
            check(loader.networkLoads.stream().noneMatch(name -> name.endsWith("$ClientReceiver")),
                    "client receiver was resolved while initializing server outer class");
            System.out.println("PASS " + checks + " assertions; 515 real FriendlyByteBuf round trips, invalid-wire/truncation rejection");
            System.out.println("PASS rejecting class loader: network outer initialized and codec exercised; client attempts=0");
            System.out.println("BOUNDARY: no Forge bootstrap, channel registration, server launch or client receive was executed");
        }
    }
}
