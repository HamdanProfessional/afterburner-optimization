package com.afterburner.client;

import com.afterburner.Features;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.device.DeviceType;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class GpuChoice {
	private static final Logger LOG = LoggerFactory.getLogger("afterburner");
	private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
	private static final String DISPLAY_CLASS = "HKLM\\SYSTEM\\CurrentControlSet\\Control\\Class\\{4d36e968-e325-11ce-bfc1-08002be10318}";
	private static final String PREFERENCES = "HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences";
	private static final String HIGH_PERFORMANCE = "GpuPreference=2;";
	private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(10000L);

	enum Kind { INTEGRATED, DISCRETE, OTHER, SKIP }

	public record Advice(String running, String faster, boolean alreadySet) {
	}

	private static final String[] SKIP_NAMES = {"microsoft basic", "microsoft remote", "remote display", "virtual", "parsec", "spacedesk",
			"displaylink", "citrix", "vmware", "hyper-v", "virtualbox", "indirect display", "idd"};
	private static final Pattern ARC_DISCRETE = Pattern.compile("arc(\\(tm\\))?\\s+(pro\\s+)?[ab]\\d{2,3}");
	private static final Pattern AMD_DISCRETE = Pattern.compile("\\brx\\s*\\d|radeon\\s*(\\(tm\\)\\s*)?pro\\b|\\br[579]\\s+\\d{3}|\\bhd\\s+\\d{4}(?!g)|firepro|radeon vii|vega\\s+(56|64)");
	private static final Pattern DRIVER_DESC = Pattern.compile("^\\s+DriverDesc\\s+REG_SZ\\s+(.+?)\\s*$");

	private static volatile @Nullable List<String> adapters;
	private static volatile boolean preferenceSet;
	private static boolean logged, toastShown;

	private GpuChoice() {
	}

	static Kind classify(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		for (String s : SKIP_NAMES) if (n.contains(s)) return Kind.SKIP;
		if (n.contains("nvidia") || n.contains("geforce") || n.contains("quadro") || n.contains("tesla")) return Kind.DISCRETE;
		if (n.contains("intel")) return ARC_DISCRETE.matcher(n).find() ? Kind.DISCRETE : Kind.INTEGRATED;
		if (n.contains("amd") || n.contains("radeon") || n.startsWith("ati ")) return AMD_DISCRETE.matcher(n).find() ? Kind.DISCRETE : Kind.INTEGRATED;
		return Kind.OTHER;
	}

	public static void probe() {
		if (!WINDOWS) return;
		Thread t = new Thread(GpuChoice::probeNow, "Afterburner graphics card check");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		t.start();
	}

	private static void probeNow() {
		try {
			List<String> found = new ArrayList<>();
			String out = run(10, "reg", "query", DISPLAY_CLASS, "/s", "/v", "DriverDesc");
			if (out != null) {
				for (String line : out.split("\\R")) {
					Matcher m = DRIVER_DESC.matcher(line);
					if (m.matches() && !found.contains(m.group(1))) found.add(m.group(1));
				}
			}
			boolean integrated = found.stream().anyMatch(n -> classify(n) == Kind.INTEGRATED);
			boolean discrete = found.stream().anyMatch(n -> classify(n) == Kind.DISCRETE);
			if (integrated && discrete) {
				String cim = run(20, "powershell", "-NoProfile", "-NonInteractive", "-Command",
						"Get-CimInstance Win32_VideoController | ForEach-Object { $_.Name + '|' + $_.ConfigManagerErrorCode }");
				if (cim != null) {
					List<String> working = new ArrayList<>();
					for (String line : cim.split("\\R")) {
						int bar = line.lastIndexOf('|');
						if (bar > 0 && line.substring(bar + 1).trim().equals("0")) working.add(line.substring(0, bar).trim());
					}
					if (!working.isEmpty()) found = working;
				}
				String java = javaPath();
				if (java != null) {
					String pref = run(10, "reg", "query", PREFERENCES, "/v", java);
					preferenceSet = pref != null && pref.contains(HIGH_PERFORMANCE);
				}
			}
			LOG.info("[Afterburner] Graphics cards: {}", found.isEmpty() ? "none found" : String.join(", ", found));
			adapters = List.copyOf(found);
			Minecraft mc = Minecraft.getInstance();
			if (mc != null) mc.execute(GpuChoice::advice);
		} catch (RuntimeException e) {
			LOG.warn("[Afterburner] Couldn't list the graphics cards", e);
		}
	}

	public static @Nullable Advice advice() {
		List<String> found = adapters;
		if (found == null) return null;
		DeviceInfo info;
		try {
			info = RenderSystem.getDevice().getDeviceInfo();
		} catch (RuntimeException e) {
			return null;
		}
		Kind running = classify(info.name());
		if (running == Kind.OTHER || running == Kind.SKIP) {
			running = info.type() == DeviceType.DISCRETE ? Kind.DISCRETE : info.type() == DeviceType.INTEGRATED ? Kind.INTEGRATED : running;
		}
		if (!logged) {
			logged = true;
			LOG.info("[Afterburner] The game runs on {} ({}, {})", info.name(), running.name().toLowerCase(Locale.ROOT), info.backendName());
		}
		if (running != Kind.INTEGRATED) return null;
		for (String name : found) {
			if (classify(name) == Kind.DISCRETE) return new Advice(info.name(), name, preferenceSet);
		}
		return null;
	}

	public static boolean preferFast() {
		String java = javaPath();
		if (java == null) {
			LOG.warn("[Afterburner] Couldn't tell which Java runs the game, so the graphics preference wasn't set");
			return false;
		}
		String out = run(10, "reg", "add", PREFERENCES, "/v", java, "/t", "REG_SZ", "/d", HIGH_PERFORMANCE, "/f");
		boolean ok = out != null;
		if (ok) preferenceSet = true;
		LOG.info("[Afterburner] Windows graphics preference for {}: {}", java, ok ? "High performance (from the next start)" : "couldn't be set");
		return ok;
	}

	public static void toastOnce() {
		if (toastShown || !Features.GPU_HINT.enabled()) return;
		Advice a = advice();
		if (a == null) return;
		toastShown = true;
		if (a.alreadySet()) return;
		SystemToast.add(Minecraft.getInstance().gui.toastManager(), TOAST, Component.translatable("afterburner.gpu.toast.title"),
				Component.translatable("afterburner.gpu.toast"));
	}

	private static @Nullable String javaPath() {
		String command = ProcessHandle.current().info().command().orElse(null);
		if (command == null) return null;
		try {
			return java.nio.file.Path.of(command).toRealPath().toString();
		} catch (java.io.IOException | RuntimeException e) {
			return command;
		}
	}

	private static @Nullable String run(int seconds, String... command) {
		try {
			Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
			p.getOutputStream().close();
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			Thread reader = new Thread(() -> {
				try (InputStream in = p.getInputStream()) {
					in.transferTo(bytes);
				} catch (java.io.IOException ignored) {
				}
			}, "Afterburner graphics card check output");
			reader.setDaemon(true);
			reader.start();
			if (!p.waitFor(seconds, TimeUnit.SECONDS)) {
				p.destroyForcibly();
				return null;
			}
			reader.join(1000);
			return p.exitValue() == 0 ? bytes.toString(Charset.defaultCharset()) : null;
		} catch (java.io.IOException e) {
			return null;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
	}
}
