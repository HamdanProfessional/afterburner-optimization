package com.afterburner.loader.legacy.runtime;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class LegacyMissing {
    private static final Map<String, Class<?>> TYPES = new ConcurrentHashMap<>();
    private static final Set<String> UNSET = ConcurrentHashMap.newKeySet();
    private static final String PREFIX = LegacyMissing.class.getName().replace('.', '/') + "$";

    private LegacyMissing() {
    }

    public abstract static class Absent {
        private Absent() {
        }
    }

    public static Class<?> type(final String internalName) {
        return TYPES.computeIfAbsent(internalName, LegacyMissing::define);
    }

    private static Class<?> define(final String internalName) {
        try {
            final Class<?> type = MethodHandles.lookup().defineClass(classFile(PREFIX + internalName.replace('/', '_')));
            LegacyEvents.LOGGER.debug("A legacy mod refers to {}, which 26.3 doesn't have; it gets a stand-in class", internalName);
            return type;
        } catch (final IllegalAccessException | LinkageError | IOException e) {
            LegacyEvents.LOGGER.debug("No stand-in class for {}", internalName, e);
            return Absent.class;
        }
    }

    public static void staticFailed(final Throwable failure, final String owner, final String field) {
        if (failure instanceof VirtualMachineError error) {
            throw error;
        }
        UNSET.add(owner + "." + field);
        LegacyEvents.LOGGER.warn("{} leaves its static field {} unset, as 26.3 can't run what sets it up: {}", owner, field,
                failure.toString());
        LegacyEvents.LOGGER.debug("{}.{} failed here", owner, field, failure);
    }

    static boolean unsetStatic(final String message) {
        if (UNSET.isEmpty() || !message.endsWith("\" is null")) {
            return false;
        }
        final int start = message.lastIndexOf("because \"");
        return start >= 0 && UNSET.contains(message.substring(start + "because \"".length(), message.length() - "\" is null".length()));
    }

    public static Object lambda(final Class<?> type, final String message) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, new StandIn(type, message));
    }

    public static String standIn(final Object object) {
        return object != null && Proxy.isProxyClass(object.getClass()) && Proxy.getInvocationHandler(object) instanceof StandIn standIn
                ? standIn.message : null;
    }

    private record StandIn(Class<?> type, String message) implements InvocationHandler {
        @Override
        public Object invoke(final Object proxy, final java.lang.reflect.Method method, final Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> type.getName() + " stand-in";
                };
            }
            if (method.isDefault()) {
                return InvocationHandler.invokeDefault(proxy, method, args);
            }
            throw new NoClassDefFoundError(message);
        }
    }

    private static byte[] classFile(final String name) throws IOException {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        final DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(0xCAFEBABE);
        out.writeShort(0);
        out.writeShort(52);
        out.writeShort(5);
        out.writeByte(1);
        out.writeUTF(name);
        out.writeByte(7);
        out.writeShort(1);
        out.writeByte(1);
        out.writeUTF("java/lang/Object");
        out.writeByte(7);
        out.writeShort(3);
        out.writeShort(0x0001 | 0x0400 | 0x1000);
        out.writeShort(2);
        out.writeShort(4);
        out.writeShort(0);
        out.writeShort(0);
        out.writeShort(0);
        out.writeShort(0);
        return bytes.toByteArray();
    }
}
