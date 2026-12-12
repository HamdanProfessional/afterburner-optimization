package com.afterburner.bench;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLongArray;

import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.util.perf.Profiler;

public final class MixinClock implements PreLaunchEntrypoint {
	private static final Map<String, AtomicLongArray> GROUPS = new ConcurrentHashMap<>();
	private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);
	private static ThreadMXBean THREADS;
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner_bench");
	private static volatile boolean installed;
	private static long mainThread = -1;

	@Override
	public void onPreLaunch() {
		if (!Boolean.getBoolean("afterburner.bench.mixinClock")) return;
		try {
			mainThread = Thread.currentThread().threadId();
			THREADS = ManagementFactory.getThreadMXBean();
			Object launcher = Class.forName("net.fabricmc.loader.impl.launch.FabricLauncherBase").getMethod("getLauncher").invoke(null);
			Field loaderField = launcher.getClass().getDeclaredField("classLoader");
			loaderField.setAccessible(true);
			Object delegate = loaderField.get(launcher);
			Field transformerField = delegate.getClass().getDeclaredField("mixinTransformer");
			transformerField.setAccessible(true);
			Object real = transformerField.get(delegate);
			Class<?> type = transformerField.getType();
			Object timed = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
				if (!method.getName().equals("transformClassBytes")) return call(real, method, args);
				int[] depth = DEPTH.get();
				if (depth[0] > 0) return call(real, method, args);
				long wall = System.nanoTime(), cpu = THREADS.getCurrentThreadCpuTime();
				depth[0] = 1;
				Object out = null;
				try {
					out = call(real, method, args);
					return out;
				} finally {
					depth[0] = 0;
					wall = System.nanoTime() - wall;
					cpu = THREADS.getCurrentThreadCpuTime() - cpu;
					AtomicLongArray group = GROUPS.computeIfAbsent(group(), k -> new AtomicLongArray(6));
					group.incrementAndGet(0);
					group.addAndGet(2, wall);
					group.addAndGet(3, cpu);
					if (out != args[2]) {
						group.incrementAndGet(1);
						group.addAndGet(4, wall);
						group.addAndGet(5, cpu);
					}
				}
			});
			transformerField.set(delegate, timed);
			installed = true;
			LOGGER.info("[MixinClock] timing Mixin's class transformer");
		} catch (Throwable t) {
			LOGGER.warn("[MixinClock] could not wrap Mixin's class transformer", t);
		}
	}

	private static String group() {
		Thread thread = Thread.currentThread();
		if (thread.threadId() == mainThread) return "main";
		return thread.getName().replaceAll("[\\s#-]*\\d+$", "");
	}

	private static Object call(Object target, Method method, Object[] args) throws Throwable {
		try {
			return method.invoke(target, args);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}

	public static void report(String where) {
		if (!installed) return;
		long processCpu = ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os ? os.getProcessCpuTime() : -1;
		LOGGER.info("[MixinClock] at {}: process CPU {} ms, main thread CPU {} ms, JVM up {} ms", where, processCpu / 1_000_000,
				THREADS.getThreadCpuTime(mainThread) / 1_000_000, ManagementFactory.getRuntimeMXBean().getUptime());
		for (Map.Entry<String, AtomicLongArray> e : new TreeMap<>(GROUPS).entrySet()) {
			AtomicLongArray g = e.getValue();
			LOGGER.info("[MixinClock]   {}: {} classes, {} ms wall, {} ms CPU; {} patched, {} ms wall, {} ms CPU", e.getKey(), g.get(0),
					g.get(2) / 1_000_000, g.get(3) / 1_000_000, g.get(1), g.get(4) / 1_000_000, g.get(5) / 1_000_000);
		}
		try {
			List<String> sections = new ArrayList<>();
			for (Profiler.Section s : Profiler.getProfiler("mixin").getSections()) {
				if (s.getTotalTime() >= 10) sections.add(s.getName() + " " + s.getTotalTime() + " ms/" + s.getTotalCount());
			}
			LOGGER.info("[MixinClock]   Mixin's profiler: {}", sections);
		} catch (Throwable t) {
			LOGGER.info("[MixinClock]   Mixin's profiler not readable: {}", t.toString());
		}
	}
}
