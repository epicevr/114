package com.immortaladdon.vangogh;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;

/** Optional read-only bridge to the OrderGuard 0.4.6 world authority. */
public final class VgOrderGuard {

    public static final String PROFESSION = "STARRY_PAINTER";
    private static final int TALENT = 1;
    private static final int EVENT = 2;

    private VgOrderGuard() {
    }

    private static final class Bridge {
        private static final MethodHandle READ = bind();

        private static MethodHandle bind() {
            try {
                Class<?> access = Class.forName("com.immortaladdon.orderguard.content.DcrAccess",
                        false, VgOrderGuard.class.getClassLoader());
                Method state = access.getMethod("state");
                Method mask = state.getReturnType().getMethod("mask", String.class);
                var lookup = MethodHandles.publicLookup();
                var painterMask = MethodHandles.insertArguments(lookup.unreflect(mask), 1, PROFESSION);
                var read = MethodHandles.filterReturnValue(lookup.unreflect(state), painterMask);
                return read.type().parameterCount() == 0 && read.type().returnType() == int.class ? read : null;
            } catch (ClassNotFoundException absent) {
                return null;
            } catch (ReflectiveOperationException | IllegalArgumentException incompatible) {
                VangoghDLC.LOGGER.warn("[Vangogh] 无法接入当前序衡的内容开关接口", incompatible);
                return null;
            }
        }
    }

    public static boolean supportsEvents(String profession) {
        return PROFESSION.equals(profession) && Bridge.READ != null;
    }

    /** No local policy store: OrderGuard owns DCR caching, validation and world changes. */
    static int mask() {
        MethodHandle read = Bridge.READ;
        if (read == null) return 0;
        try {
            return (int) read.invokeExact();
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("序衡内容开关读取失败", failure);
        }
    }

    static boolean eventsEnabled() { return eventsEnabled(mask()); }

    static boolean eventsEnabled(int mask) { return (mask & EVENT) == 0; }

    static boolean talentsEnabled() { return talentsEnabled(mask()); }

    static boolean talentsEnabled(int mask) { return (mask & (EVENT | TALENT)) == 0; }
}
