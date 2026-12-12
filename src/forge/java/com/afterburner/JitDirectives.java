package com.afterburner;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.management.ObjectName;

public final class JitDirectives {
	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("afterburner");
	private static final boolean ON = Boolean.parseBoolean(System.getProperty("afterburner.asmJit", "true"))
			&& Runtime.getRuntime().availableProcessors() <= 4;
	private static final String STARTUP_ONLY = "org/objectweb/asm/*.*,org/spongepowered/*.*,"
			+ "net/fabricmc/loader/impl/*.*,"
			+ "cpw/mods/modlauncher/*.*,net/minecraftforge/securemodules/*.*,net/minecraftforge/fml/loading/*.*,"
			+ "net/minecraftforge/accesstransformer/*.*,"
			+ "cpw/mods/cl/*.*,cpw/mods/jarhandling/*.*,cpw/mods/niofs/*.*,net/neoforged/fml/loading/*.*,"
			+ "net/neoforged/fml/classloading/*.*,net/neoforged/fml/jarcontents/*.*,net/neoforged/neoforgespi/transformation/*.*,"
			+ "net/neoforged/accesstransformer/*.*";
	private static final String IN_GAME = "org/spongepowered/asm/mixin/injection/callback/*.*,"
			+ "org/spongepowered/asm/mixin/injection/invoke/arg/*.*,org/spongepowered/asm/synthetic/*.*";
	private static final AtomicBoolean STARTED = new AtomicBoolean();

	private JitDirectives() {
	}

	public static void install(String from) {
		if (!ON) return;
		if (from.equals("loader") && !Boolean.parseBoolean(System.getProperty("afterburner.jit.early", "true"))) return;
		if (!STARTED.compareAndSet(false, true)) return;
		long start = System.nanoTime();
		Thread thread = new Thread(() -> add(from, start), "Afterburner JIT directives");
		thread.setDaemon(true);
		thread.start();
	}

	private static void add(String from, long start) {
		Path file = null;
		try {
			file = Path.of(System.getProperty("java.io.tmpdir"), "afterburner-jit-" + ProcessHandle.current().pid() + ".json");
			Files.writeString(file, directives());
			String way = "directly";
			Object result = null;
			if (!Boolean.getBoolean("afterburner.jit.jmx")) {
				try {
					result = addDirectly(file.toString());
				} catch (Throwable e) {
					way = "through the management server (" + e.getClass().getSimpleName() + ")";
				}
			} else {
				way = "through the management server";
			}
			if (result == null) {
				result = ManagementFactory.getPlatformMBeanServer().invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"),
						"compilerDirectivesAdd", new Object[]{new String[]{file.toString()}}, new String[]{String[].class.getName()});
			}
			LOGGER.info("[Afterburner] JIT ({} cores): class loading code left to the quick compiler, from the {}, {} in {} ms ({})",
					Runtime.getRuntime().availableProcessors(), from, way, (System.nanoTime() - start) / 1_000_000,
					String.valueOf(result).trim());
		} catch (Throwable e) {
		} finally {
			try {
				if (file != null) Files.deleteIfExists(file);
			} catch (Throwable ignored) {
			}
		}
	}

	private static Object addDirectly(String file) throws Throwable {
		Class<?> unsafeType = Class.forName("jdk.internal.misc.Unsafe");
		Object unsafe = unsafeType.getMethod("getUnsafe").invoke(null);
		Field implLookup = MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
		Object base = unsafeType.getMethod("staticFieldBase", Field.class).invoke(unsafe, implLookup);
		long offset = (long) unsafeType.getMethod("staticFieldOffset", Field.class).invoke(unsafe, implLookup);
		MethodHandles.Lookup lookup = (MethodHandles.Lookup) unsafeType.getMethod("getReference", Object.class, long.class).invoke(unsafe, base, offset);
		ClassLoader platform = ClassLoader.getPlatformClassLoader();
		Class.forName("com.sun.management.internal.PlatformMBeanProviderImpl", true, platform);
		Class<?> command = Class.forName("com.sun.management.internal.DiagnosticCommandImpl", true, platform);
		Object bean = lookup.findStatic(command, "getDiagnosticCommandMBean",
				MethodType.methodType(Class.forName("com.sun.management.DiagnosticCommandMBean", false, platform))).invoke();
		if (bean == null) throw new UnsupportedOperationException("no diagnostic commands");
		MethodHandle execute = lookup.findVirtual(command, "executeDiagnosticCommand", MethodType.methodType(String.class, String.class));
		return (String) execute.invoke(bean, "Compiler.directives_add " + file);
	}

	private static String directives() {
		return "[{ match: " + patterns(IN_GAME) + ", c2: { Exclude: false } }, { match: "
				+ patterns(System.getProperty("afterburner.jit.exclude", STARTUP_ONLY)) + ", c2: { Exclude: true } }]";
	}

	private static String patterns(String list) {
		StringBuilder out = new StringBuilder("[");
		for (String pattern : list.split(",")) {
			if (pattern.isBlank()) continue;
			if (out.length() > 1) out.append(", ");
			out.append('"').append(pattern.trim()).append('"');
		}
		return out.append(']').toString();
	}
}
