package com.afterburner.network;

import com.afterburner.Afterburner;
import com.afterburner.Platform;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SlowLinks {
	private static final AttributeKey<Boolean> SLOW = AttributeKey.valueOf("afterburner_slow");
	private static final Path FILE = Platform.configDir().resolve("afterburner-slow-players.txt");
	public static final int DISTANCE = Math.max(2, Integer.getInteger("afterburner.slowDistance", 6));
	private static final long HOLD_MILLIS = 5 * 60 * 1000L;

	private static final Map<String, Integer> NAMED = new ConcurrentHashMap<>();
	private static final Map<UUID, Watch> WATCHES = new HashMap<>();
	private static volatile MinecraftServer server;
	private static int ticks;
	private static boolean loaded;
	private static boolean anyHeld;
	private static volatile boolean anyNamed;
	private static final Map<String, String> KEYS = new ConcurrentHashMap<>();

	private SlowLinks() {
	}

	private static final class Watch {
		int bits;
		long slowUntil;
	}

	public static boolean slow(Channel channel) {
		return channel != null && Boolean.TRUE.equals(channel.attr(SLOW).get());
	}

	public static boolean any() {
		return anyHeld || anyNamed;
	}

	public static int defaultLevel() {
		return com.afterburner.Features.FAST_COMPRESSION.enabled() ? Math.clamp(Integer.getInteger("afterburner.compressionLevel", 4), 1, 9) : -1;
	}

	public static int cap(ServerPlayer player, int distance) {
		if (!anyHeld && !anyNamed) return distance;
		String given = player.getGameProfile().getName();
		String name = KEYS.get(given);
		if (name == null) {
			if (KEYS.size() >= 1024) KEYS.clear();
			name = key(given);
			KEYS.put(given, name);
		}
		Integer named = NAMED.get(name);
		if (named != null) return Math.min(distance, named);
		Watch watch = WATCHES.get(player.getUUID());
		if (watch != null && watch.slowUntil > System.currentTimeMillis()) return Math.min(distance, DISTANCE);
		return distance;
	}

	public static void running(net.minecraft.server.MinecraftServer started) {
		server = started;
	}

	public static void tick() {
		if (server == null || ++ticks % 20 != 0) return;
		load();
		long now = System.currentTimeMillis();
		Set<UUID> online = new HashSet<>();
		boolean held = false;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			online.add(player.getUUID());
			Channel channel = player.connection.getConnection().channel();
			if (channel == null) continue;
			Watch watch = WATCHES.computeIfAbsent(player.getUUID(), id -> new Watch());
			watch.bits = ((watch.bits << 1) | (channel.isWritable() ? 0 : 1)) & 0x3FF;
			boolean named = NAMED.containsKey(key(player.getGameProfile().getName()));
			if (Integer.bitCount(watch.bits) >= 6) {
				if (watch.slowUntil < now) {
					Afterburner.LOGGER.info("{}'s connection is backed up: view distance {} for them, packed the strongest", player.getGameProfile().getName(), DISTANCE);
				}
				watch.slowUntil = now + HOLD_MILLIS;
			}
			channel.attr(SLOW).set(named || watch.slowUntil > now);
			held |= watch.slowUntil > now;
		}
		anyHeld = held;
		WATCHES.keySet().retainAll(online);
	}

	public static synchronized Map<String, Integer> named() {
		load();
		return new HashMap<>(NAMED);
	}

	public static synchronized void add(String name, int distance) {
		load();
		NAMED.put(key(name), Math.max(2, distance));
		anyNamed = true;
		save();
	}

	public static synchronized boolean remove(String name) {
		load();
		boolean had = NAMED.remove(key(name)) != null;
		anyNamed = !NAMED.isEmpty();
		save();
		return had;
	}

	private static String key(String name) {
		return name.toLowerCase(Locale.ROOT);
	}

	private static synchronized void load() {
		if (loaded) return;
		loaded = true;
		if (!Files.exists(FILE)) return;
		try {
			for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
				line = line.strip();
				if (line.isEmpty() || line.startsWith("//")) continue;
				int eq = line.indexOf('=');
				try {
					NAMED.put(key(eq < 0 ? line : line.substring(0, eq).strip()),
							eq < 0 ? DISTANCE : Math.max(2, Integer.parseInt(line.substring(eq + 1).strip())));
				} catch (NumberFormatException e) {
					Afterburner.LOGGER.warn("{}: not a number in '{}'", FILE.getFileName(), line);
				}
			}
		} catch (IOException e) {
			Afterburner.LOGGER.warn("Could not read {}", FILE, e);
		}
		anyNamed = !NAMED.isEmpty();
	}

	private static void save() {
		List<String> lines = new ArrayList<>();
		lines.add("// Players with a slow connection: name or name=view distance. Kept by /afterburner slow.");
		NAMED.forEach((name, distance) -> lines.add(name + "=" + distance));
		try {
			Files.createDirectories(FILE.getParent());
			Files.write(FILE, lines, StandardCharsets.UTF_8);
		} catch (IOException e) {
			Afterburner.LOGGER.warn("Could not write {}", FILE, e);
		}
	}
}
