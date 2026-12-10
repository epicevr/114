import java.io.InputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.launch.platform.container.ContainerHandleVirtual;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.service.*;

/** Runs the real Mixin transformer over the packaged config and the installed target bytes. */
public final class VgMixinCheck {
    private static final String CATALOG = "com.immortaladdon.orderguard.content.ContentCapabilityCatalog";
    private static final String ROUTE = "com.tearhpi.immortal.mainmap.route.RouteMapService";

    public static void main(String[] args) throws Exception {
        var service = new OfflineService();
        var get = MixinService.class.getDeclaredMethod("getInstance");
        get.setAccessible(true);
        var singleton = get.invoke(null);
        install(singleton, "service", service);
        install(singleton, "propertyService", new Properties());
        MixinBootstrap.init();
        MixinEnvironment.init(MixinEnvironment.Phase.DEFAULT);
        var env = MixinEnvironment.getDefaultEnvironment().setSide(MixinEnvironment.Side.valueOf(args[0]));
        Mixins.addConfiguration("vangogh.mixins.json");
        var constructor = Class.forName("org.spongepowered.asm.mixin.transformer.MixinTransformer").getDeclaredConstructor();
        constructor.setAccessible(true);
        var transformer = (IMixinTransformer) constructor.newInstance();
        transform(transformer, env, service, ROUTE, "enterNode", "vangogh$enterNode");
        if (args[1].equals("present")) {
            var catalog = transform(transformer, env, service, CATALOG, "supported", "vangogh$supportsEvents");
            assertCall(catalog, "noWeapons", "vangogh$noIndependentWeapons");
            var target = Path.of(args[2]).resolve(catalog.name + ".class");
            Files.createDirectories(target.getParent());
            var writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
            catalog.accept(writer);
            Files.write(target, writer.toByteArray());
        } else if (service.getResourceAsStream(CATALOG.replace('.', '/') + ".class") != null) {
            throw new AssertionError("Absent case must not have OrderGuard on its classpath");
        }
        System.out.println("PASS packaged mixins " + args[0] + " / OrderGuard " + args[1]);
    }

    private static ClassNode transform(IMixinTransformer transformer, MixinEnvironment env, OfflineService service,
                                       String target, String entry, String handler) throws Exception {
        ClassNode node = service.getClassNode(target);
        if (!transformer.transformClass(env, target, node)) throw new AssertionError("No transformation: " + target);
        assertCall(node, entry, handler);
        return node;
    }

    private static void assertCall(ClassNode node, String entry, String handler) {
        for (var method : node.methods) if (method.name.equals(entry)) {
            for (var instruction : method.instructions) if (instruction instanceof MethodInsnNode call
                    && call.name.contains(handler)) return;
        }
        throw new AssertionError(node.name + " did not wire " + handler);
    }

    private static void install(Object singleton, String name, Object value) throws Exception {
        Field field = MixinService.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(singleton, value);
    }

    private static final class OfflineService extends MixinServiceAbstract
            implements IClassProvider, IClassBytecodeProvider, ITransformerProvider {
        public String getName() { return "VangoghOfflineAudit"; }
        public boolean isValid() { return true; }
        public MixinEnvironment.Phase getInitialPhase() { return MixinEnvironment.Phase.DEFAULT; }
        public IClassProvider getClassProvider() { return this; }
        public IClassBytecodeProvider getBytecodeProvider() { return this; }
        public ITransformerProvider getTransformerProvider() { return this; }
        public IClassTracker getClassTracker() { return null; }
        public IMixinAuditTrail getAuditTrail() { return null; }
        public List<String> getPlatformAgents() { return List.of(); }
        public IContainerHandle getPrimaryContainer() { return new ContainerHandleVirtual("vangogh-audit"); }
        public InputStream getResourceAsStream(String name) { return VgMixinCheck.class.getClassLoader().getResourceAsStream(name); }
        public URL[] getClassPath() { return new URL[0]; }
        public Class<?> findClass(String name) throws ClassNotFoundException { return findClass(name, false); }
        public Class<?> findClass(String name, boolean initialize) throws ClassNotFoundException {
            return Class.forName(name, initialize, VgMixinCheck.class.getClassLoader());
        }
        public Class<?> findAgentClass(String name, boolean initialize) throws ClassNotFoundException { return findClass(name, initialize); }
        public ClassNode getClassNode(String name) throws ClassNotFoundException, IOException { return getClassNode(name, true); }
        public ClassNode getClassNode(String name, boolean transformers) throws ClassNotFoundException, IOException {
            try (InputStream stream = getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (stream == null) throw new ClassNotFoundException(name);
                var node = new ClassNode();
                new ClassReader(stream).accept(node, 0);
                return node;
            }
        }
        public List<ITransformer> getTransformers() { return List.of(); }
        public List<ITransformer> getDelegatedTransformers() { return List.of(); }
        public void addTransformerExclusion(String name) { }
    }

    private static final class Properties implements IGlobalPropertyService {
        private record Key(String value) implements IPropertyKey { }
        private final Map<IPropertyKey, Object> values = new HashMap<>();
        public IPropertyKey resolveKey(String name) { return new Key(name); }
        @SuppressWarnings("unchecked") public <T> T getProperty(IPropertyKey key) { return (T) values.get(key); }
        public void setProperty(IPropertyKey key, Object value) { values.put(key, value); }
        public <T> T getProperty(IPropertyKey key, T fallback) { T value = getProperty(key); return value == null ? fallback : value; }
        public String getPropertyString(IPropertyKey key, String fallback) { Object value = getProperty(key); return value == null ? fallback : value.toString(); }
    }
}
