import io.netty.buffer.Unpooled;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkRegistry;

/** Actual FriendlyByteBuf codec and common/client class-loading boundary; no gameplay mocks. */
public final class PaintNetworkChecks {
    private static int checks;
    private static Constructor<?> constructor;
    private static Method encode, decode;
    private static void need(boolean value, String why) { checks++; if (!value) throw new AssertionError(why); }
    private static Object[] values(int kind, int layers, int cap, int life, int age) {
        return new Object[]{kind, new UUID(4, 9), 255, new UUID(18, 23), true, layers, cap,
                -29999999.7, -64.25, 29999999.1, 4.2, 64.0, -8.1, 6f, life, Long.MAX_VALUE, age};
    }
    private static Object packet(Object[] args) throws Exception { return constructor.newInstance(args); }
    private static void reject(Object[] args) throws Exception {
        try { packet(args); throw new AssertionError("invalid state accepted"); }
        catch (InvocationTargetException e) { need(e.getCause() instanceof IllegalArgumentException, "constructor validation"); }
    }
    private static final class BoundaryLoader extends URLClassLoader {
        int clientAttempts;
        BoundaryLoader(Path path) throws Exception { super(new URL[]{path.toUri().toURL()}, PaintNetworkChecks.class.getClassLoader()); }
        @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("com.immortaladdon.vangogh.client.") || name.startsWith("net.minecraft.client.")) { clientAttempts++; throw new ClassNotFoundException(name); }
            if (!name.startsWith("com.immortaladdon.vangogh.PaintVfxNetwork")
                    && !name.startsWith("com.immortaladdon.vangogh.DomainPaintNetwork")
                    && !name.startsWith("com.immortaladdon.vangogh.StarryVfxNetwork")) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name); if (c == null) c = findClass(name); if (resolve) resolveClass(c); return c;
            }
        }
    }
    public static void main(String[] args) throws Exception {
        try (BoundaryLoader loader = new BoundaryLoader(Path.of(args[0]))) {
            Class<?> outer = Class.forName("com.immortaladdon.vangogh.PaintVfxNetwork", true, loader);
            outer.getDeclaredMethods();
            Class<?> type = Class.forName(outer.getName() + "$Packet", true, loader);
            constructor = type.getConstructor(int.class, UUID.class, int.class, UUID.class, boolean.class, int.class, int.class,
                    double.class, double.class, double.class, double.class, double.class, double.class, float.class, int.class, long.class, int.class);
            encode = type.getDeclaredMethod("encode", type, FriendlyByteBuf.class); encode.setAccessible(true);
            decode = type.getDeclaredMethod("decode", FriendlyByteBuf.class); decode.setAccessible(true);
            Random rng = new Random(42); byte[] valid = null; int largest = 0;
            for (int n = 0; n < 512; n++) {
                int life = 1 + rng.nextInt(200); Object[] data = values(n % 4, n % 15, 1 + n % 14, life, rng.nextInt(life));
                data[1] = new UUID(rng.nextLong(), rng.nextLong()); data[15] = rng.nextLong();
                Object p = packet(data); FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
                try {
                    encode.invoke(null, p, b); largest = Math.max(largest, b.readableBytes());
                    if (valid == null) { valid = new byte[b.readableBytes()]; b.getBytes(0, valid); }
                    need(p.equals(decode.invoke(null, b)), "actual codec round trip"); need(!b.isReadable(), "no trailing payload");
                } finally { b.release(); }
            }
            for (int bad : new int[]{-1, 4, 255}) { Object[] p = values(0, 1, 8, 35, 0); p[0] = bad; reject(p); }
            for (int lane : new int[]{5, 6, 14, 16}) for (int bad : new int[]{-1, 0, 15, 201, Integer.MAX_VALUE}) {
                Object[] p = values(0, 1, 8, 35, 0); p[lane] = bad;
                if (lane == 5 && bad == 0 || lane == 16 && bad == 0 || lane == 14 && bad == 15) continue;
                if (lane == 16 && bad == 15) continue;
                reject(p);
            }
            for (int lane = 7; lane <= 12; lane++) for (double bad : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
                Object[] p = values(0, 1, 8, 35, 0); p[lane] = bad; reject(p);
            }
            for (float bad : new float[]{Float.NaN, 0, -1, 6.1f}) { Object[] p = values(0, 1, 8, 35, 0); p[13] = bad; reject(p); }
            for (int n = 0; n < valid.length; n++) {
                FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.wrappedBuffer(Arrays.copyOf(valid, n)));
                try { try { decode.invoke(null, b); throw new AssertionError("truncated wire accepted"); }
                    catch (InvocationTargetException e) { need(e.getCause() instanceof RuntimeException, "truncated wire rejected"); } }
                finally { b.release(); }
            }
            Method compatible = outer.getDeclaredMethod("compatible", String.class); compatible.setAccessible(true);
            need((boolean) compatible.invoke(null, "1"), "own optional version");
            need((boolean) compatible.invoke(null, NetworkRegistry.ABSENT.version()), "old clients may omit visual channel");
            need((boolean) compatible.invoke(null, NetworkRegistry.ACCEPTVANILLA), "vanilla clients may omit visual channel");
            need(!(boolean) compatible.invoke(null, "2"), "incompatible present version rejected");
            domainChecks(loader);
            need(loader.clientAttempts == 0, "dedicated server resolves zero client classes");
            System.out.println("PaintNetworkChecks PASS checks=" + checks + " maxPayloadBytes=" + largest + " clientClassAttempts=" + loader.clientAttempts);
        }
    }
    private static void domainChecks(ClassLoader loader) throws Exception {
        Class<?> outer = Class.forName("com.immortaladdon.vangogh.DomainPaintNetwork", true, loader); outer.getDeclaredMethods();
        Class<?> type = Class.forName(outer.getName() + "$Packet", true, loader);
        Class<?> oldType = Class.forName("com.immortaladdon.vangogh.StarryVfxNetwork$Packet", true, loader);
        Class<?>[] legacySignature = {UUID.class, long.class, double.class, double.class, double.class, float.class, float.class, int.class, int.class, boolean.class};
        Class<?>[] signature = Arrays.copyOf(legacySignature, 12); signature[10] = signature[11] = boolean.class;
        Constructor<?> ctor = type.getConstructor(signature), oldCtor = oldType.getConstructor(legacySignature);
        Method write = type.getDeclaredMethod("encode", type, FriendlyByteBuf.class); write.setAccessible(true);
        Method read = type.getDeclaredMethod("decode", FriendlyByteBuf.class); read.setAccessible(true);
        Method oldWrite = oldType.getDeclaredMethod("encode", oldType, FriendlyByteBuf.class); oldWrite.setAccessible(true);
        Object[] base = {new UUID(7, 11), 42L, -29999999.7, -64.0, 29999999.2, -179.9f, 12f, 160, 160, false};
        for (boolean yellow : new boolean[]{false, true}) for (boolean river : new boolean[]{false, true}) for (boolean stop : new boolean[]{false, true}) {
            base[9] = stop; Object[] args = Arrays.copyOf(base, 12); args[10] = yellow; args[11] = river;
            Object p = ctor.newInstance(args); FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer()), old = new FriendlyByteBuf(Unpooled.buffer());
            try {
                write.invoke(null, p, b); oldWrite.invoke(null, oldCtor.newInstance(base), old);
                need(b.readableBytes() == old.readableBytes() + 3, "sidecar v2 adds two booleans and one portrait byte");
                for (int n = 0; n < old.readableBytes(); n++) need(b.getByte(n) == old.getByte(n), "sidecar legacy field byte order");
                need(b.getBoolean(b.readableBytes() - 3) == yellow && b.getBoolean(b.readableBytes() - 2) == river
                        && b.getUnsignedByte(b.readableBytes()-1)==0, "four visual tone/river combinations and default portrait");
                need(p.equals(read.invoke(null, b)) && !b.isReadable(), "domain actual codec full-field roundtrip");
            } finally { b.release(); old.release(); }
        }
        for (int lane : new int[]{2, 3, 4, 5, 6, 7, 8}) {
            Object[] args = Arrays.copyOf(base, 12); args[10] = false; args[11] = false;
            if (lane < 5) args[lane] = Double.NaN;
            else if (lane < 7) args[lane] = Float.NaN;
            else args[lane] = -1;
            try { ctor.newInstance(args); throw new AssertionError("invalid domain state accepted"); }
            catch (InvocationTargetException e) { need(e.getCause() instanceof IllegalArgumentException, "domain bounds fail closed"); }
        }
        Method optional = outer.getDeclaredMethod("compatible", String.class); optional.setAccessible(true);
        need((boolean) optional.invoke(null, NetworkRegistry.ABSENT.version()), "domain sidecar optional for old clients");
    }
}
