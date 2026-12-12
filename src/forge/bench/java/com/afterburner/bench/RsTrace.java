package com.afterburner.bench;

import net.neoforged.neoforge.common.NeoForge;
import com.afterburner.Afterburner;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;

public final class RsTrace {
	public static final boolean ON = System.getProperty("afterburner.rsTrace") != null;
	private static final String PREFIX = System.getProperty("afterburner.rsTrace");
	private static final long FROM = Long.getLong("afterburner.rsTraceFrom", 0);
	private static final long TO = Long.getLong("afterburner.rsTraceTo", -1);
	private static final String MSPT = System.getProperty("afterburner.rsMspt");
	private static final TreeMap<String, long[]> COUNTS = new TreeMap<>();
	private static final List<String> CHECKPOINTS = new ArrayList<>();
	private static final java.util.HashMap<Integer, String> BLOCK_NAMES = new java.util.HashMap<>();
	private static final byte[] NL = {'\n'};
	private static MessageDigest digest;
	private static BufferedWriter window;
	private static long tick;
	private static long tickStart, cpuStart;
	private static volatile MinecraftServer server;
	private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();
	private static final LongArrayList CPU = new LongArrayList();
	private static final LongArrayList TICKS = new LongArrayList();

	private RsTrace() {
	}

	public static void register() {
		NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> server = event.getServer());
		NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> server = null);
		if (ON) {
			try {
				digest = MessageDigest.getInstance("SHA-256");
				if (TO >= FROM) window = Files.newBufferedWriter(Path.of(PREFIX + ".txt"), StandardCharsets.US_ASCII);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
			NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> finish());
		}
		NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> {
			MinecraftServer server = RsTrace.server;
			if (server == null) return;
			tick = server.getTickCount();
			tickStart = System.nanoTime();
			cpuStart = THREADS.getCurrentThreadCpuTime();
		});
		NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
			MinecraftServer server = RsTrace.server;
			if (server == null) return;
			if (MSPT != null && tick > 300) {
				TICKS.add(System.nanoTime() - tickStart);
				CPU.add(THREADS.getCurrentThreadCpuTime() - cpuStart);
			}
			if (!ON) return;
			for (ServerLevel level : server.getAllLevels()) hashBoxes(level);
			if (tick % 100 == 0) CHECKPOINTS.add(tick + " " + hex(snapshot()));
		});
		if (MSPT != null) {
			NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
				long[] t = TICKS.toLongArray();
				Arrays.sort(t);
				if (t.length == 0) return;
				long sum = 0;
				for (long v : t) sum += v;
				String line = String.format("ticks %d mean %.3f p50 %.3f p90 %.3f p99 %.3f max %.3f ms%n", t.length, sum / 1e6 / t.length,
						t[t.length / 2] / 1e6, t[(int) (t.length * 0.9)] / 1e6, t[(int) (t.length * 0.99)] / 1e6, t[t.length - 1] / 1e6);
				long[] c = CPU.toLongArray();
				Arrays.sort(c);
				long csum = 0;
				for (long v : c) csum += v;
				line += String.format("cpu mean %.3f p50 %.3f p90 %.3f p99 %.3f ms%n", csum / 1e6 / c.length, c[c.length / 2] / 1e6, c[(int) (c.length * 0.9)] / 1e6, c[(int) (c.length * 0.99)] / 1e6);
				try {
					Files.writeString(Path.of(MSPT), line);
				} catch (IOException e) {
					Afterburner.LOGGER.error("rsMspt", e);
				}
			});
		}
	}

	public static String name(Object type) {
		if (type instanceof Block b) return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).toString();
		if (type instanceof net.minecraft.world.level.material.Fluid f) return net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(f).toString();
		return String.valueOf(type);
	}

	private static byte[] snapshot() {
		try {
			return ((MessageDigest) digest.clone()).digest();
		} catch (CloneNotSupportedException e) {
			throw new RuntimeException(e);
		}
	}

	private static String hex(byte[] b) {
		StringBuilder s = new StringBuilder();
		for (byte v : b) s.append(String.format("%02x", v));
		return s.toString();
	}

	public static void log(String kind, String detail) {
		if (!ON || digest == null || !Thread.currentThread().getName().equals("Server thread")) return;
		String line = tick + " " + kind + " " + detail;
		synchronized (RsTrace.class) {
			long[] c = COUNTS.computeIfAbsent(kind, k -> new long[1]);
			c[0]++;
			if (kind.equals("N")) {
				int sp = detail.indexOf(' ');
				int sp2 = detail.indexOf(' ', sp + 1);
				String id = detail.substring(sp + 1, sp2);
				COUNTS.computeIfAbsent("N:" + BLOCK_NAMES.computeIfAbsent(Integer.parseInt(id), i -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(Block.stateById(i).getBlock()).getPath()), k -> new long[1])[0]++;
			}
			byte[] bytes = line.getBytes(StandardCharsets.US_ASCII);
			digest.update(bytes);
			digest.update(NL);
			if (window != null && tick >= FROM && tick <= TO) {
				try {
					window.write(line);
					window.write('\n');
				} catch (IOException e) {
					throw new RuntimeException(e);
				}
			}
		}
	}

	private static void hashBoxes(ServerLevel level) {
		String boxes = System.getProperty("afterburner.rsTraceBox");
		if (boxes == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		long h = 1125899906842597L;
		List<String> extra = new ArrayList<>();
		for (String box : boxes.split(";")) {
			String[] v = box.split(",");
			int x1 = Integer.parseInt(v[0].strip()), y1 = Integer.parseInt(v[1].strip()), z1 = Integer.parseInt(v[2].strip());
			int x2 = Integer.parseInt(v[3].strip()), y2 = Integer.parseInt(v[4].strip()), z2 = Integer.parseInt(v[5].strip());
			for (int x = x1; x <= x2; x++) {
				for (int y = y1; y <= y2; y++) {
					for (int z = z1; z <= z2; z++) {
						p.set(x, y, z);
						h = 31 * h + Block.getId(level.getBlockState(p));
						BlockEntity be = level.getBlockEntity(p);
						if (be != null) {
							CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
							extra.add(x + "," + y + "," + z + ":" + tag);
						}
					}
				}
			}
			List<Entity> entities = level.getEntities((Entity) null, new AABB(x1, y1, z1, x2 + 1, y2 + 1, z2 + 1), e -> true);
			for (Entity e : entities) {
				extra.add(e.getType().toShortString() + "@" + Double.doubleToLongBits(e.getX()) + "," + Double.doubleToLongBits(e.getY()) + "," + Double.doubleToLongBits(e.getZ())
						+ "#" + (e instanceof net.minecraft.world.entity.item.ItemEntity ie ? ie.getItem().getCount() + ie.getItem().getItem().toString() + ie.getAge() : ""));
			}
		}
		extra.sort(null);
		log("H", Long.toHexString(h) + " " + Integer.toHexString(String.join("|", extra).hashCode()) + " " + extra.size());
	}

	private static void finish() {
		try {
			if (window != null) window.close();
			Afterburner.LOGGER.info(com.afterburner.redstone.WireReads.summary());
			Afterburner.LOGGER.info(com.afterburner.redstone.RsWireOrder.summary());
			Afterburner.LOGGER.info(com.afterburner.redstone.RsWireMemo.summary());
			Afterburner.LOGGER.info(com.afterburner.redstone.RwNeighborPos.summary());
			StringBuilder s = new StringBuilder();
			s.append("digest ").append(hex(digest.digest())).append('\n');
			for (var e : COUNTS.entrySet()) s.append("count ").append(e.getKey()).append(' ').append(e.getValue()[0]).append('\n');
			for (String c : CHECKPOINTS) s.append("checkpoint ").append(c).append('\n');
			s.append("lasttick ").append(tick).append('\n');
			Files.writeString(Path.of(PREFIX + ".sum"), s.toString());
		} catch (IOException e) {
			Afterburner.LOGGER.error("rsTrace", e);
		}
	}
}
