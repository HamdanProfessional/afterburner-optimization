package com.afterburner.bench.client;

import com.afterburner.Features;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.world.phys.HitResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class PingProbe {
	private static volatile long swungAt;

	private PingProbe() {
	}

	private static final java.util.concurrent.ConcurrentLinkedQueue<String> RECENT = new java.util.concurrent.ConcurrentLinkedQueue<>();

	public static void sent(Packet<?> packet) {
		if (packet == ServerboundPunchPacket.INSTANCE) swungAt = System.nanoTime();
		if (RECENT.size() < 30) RECENT.add(packet.getClass().getSimpleName());
	}

	private static InputConstants.Key attackKey(Minecraft mc) {
		try {
			java.lang.reflect.Field f = KeyMapping.class.getDeclaredField("key");
			f.setAccessible(true);
			return (InputConstants.Key) f.get(mc.options.keyAttack);
		} catch (ReflectiveOperationException e) {
			return InputConstants.Type.MOUSE.getOrCreate(0);
		}
	}

	private static int clicks(Minecraft mc) {
		try {
			java.lang.reflect.Field f = KeyMapping.class.getDeclaredField("clickCount");
			f.setAccessible(true);
			return f.getInt(mc.options.keyAttack);
		} catch (ReflectiveOperationException e) {
			return -1;
		}
	}

	private static int missTime(Minecraft mc) {
		try {
			java.lang.reflect.Field f = Minecraft.class.getDeclaredField("missTime");
			f.setAccessible(true);
			return f.getInt(mc);
		} catch (ReflectiveOperationException e) {
			return -1;
		}
	}

	private static String why(Minecraft mc) {
		if (mc.player == null || mc.level == null) return "no player";
		if (mc.gui.screen() != null) return "screen open: " + mc.gui.screen().getClass().getSimpleName();
		if (mc.player.isUsingItem()) return "using an item";
		if (mc.hitResult == null) return "no hit result";
		return "crosshair on " + mc.hitResult.getType();
	}

	public static void init() {
		String trials = System.getProperty("afterburner.pingtest");
		if (trials == null) return;
		int n = Integer.parseInt(trials.trim());
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			Thread t = new Thread(() -> run(client, n), "Afterburner ping probe");
			t.setDaemon(true);
			t.start();
		});
	}

	private static <T> T onMain(Minecraft mc, java.util.function.Supplier<T> job) throws InterruptedException {
		java.util.concurrent.CompletableFuture<T> future = new java.util.concurrent.CompletableFuture<>();
		mc.execute(() -> {
			try {
				future.complete(job.get());
			} catch (RuntimeException e) {
				future.completeExceptionally(e);
			}
		});
		try {
			return future.get(5, java.util.concurrent.TimeUnit.SECONDS);
		} catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
			return null;
		}
	}

	private static boolean missing(Minecraft mc) {
		return mc.player != null && mc.level != null && mc.gui.screen() == null && !mc.player.isUsingItem()
				&& mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.MISS;
	}

	private static void run(Minecraft mc, int trials) {
		Random random = new Random(7);
		List<Double> delays = new ArrayList<>();
		List<Integer> pings = new ArrayList<>();
		int skipped = 0;
		int notClear = 0;
		int noSwing = 0;
		List<String> notes = new ArrayList<>();
		try {
			Thread.sleep(8000);
			notes.add("ping shown at start: " + latency(mc) + " ms, fps " + onMain(mc, mc::getFps));
			notes.add("state: " + onMain(mc, () -> "mode " + mc.gameMode.getPlayerMode() + ", holding " + mc.player.getMainHandItem()
					+ ", handsBusy " + mc.player.isHandsBusy() + ", overlay " + mc.gui.overlay() + ", screen " + mc.gui.screen()
					+ ", attack key down " + mc.options.keyAttack.isDown() + ", attack key " + mc.options.keyAttack.saveString()
					+ ", paused " + mc.isPaused() + ", level " + mc.level.dimension().identifier()));
			float[][] looks = {{-90, 0}, {-75, 0}, {-60, 0}, {-60, 90}, {-60, 180}, {-60, 270}, {-35, 0}, {-35, 90}, {-35, 180}, {-35, 270},
					{-10, 0}, {-10, 90}, {-10, 180}, {-10, 270}};
			boolean found = false;
			for (float[] look : looks) {
				onMain(mc, () -> {
					mc.player.setXRot(look[0]);
					mc.player.setYRot(look[1]);
					return null;
				});
				Thread.sleep(300);
				if (Boolean.TRUE.equals(onMain(mc, () -> missing(mc)))) {
					found = true;
					notes.add("looking at pitch " + look[0] + " yaw " + look[1]);
					break;
				}
			}
			if (!found) notes.add("no direction with nothing in reach; no clicks made");
			if (found) {
				notes.add("direct: " + onMain(mc, () -> {
					try {
						java.lang.reflect.Field miss = Minecraft.class.getDeclaredField("missTime");
						miss.setAccessible(true);
						java.lang.reflect.Method attack = Minecraft.class.getDeclaredMethod("startAttack");
						attack.setAccessible(true);
						int before = miss.getInt(mc);
						swungAt = 0;
						RECENT.clear();
						Object result = attack.invoke(mc);
						return "missTime " + before + " -> " + miss.getInt(mc) + ", startAttack returned " + result + ", swing seen " + (swungAt != 0) + ", sent " + RECENT;
					} catch (ReflectiveOperationException | RuntimeException e) {
						return "failed: " + e;
					}
				}));
			}
			for (int i = 0; found && i < trials; i++) {
				Thread.sleep(900 + random.nextInt(50));
				String shown = latency(mc);
				if (!shown.equals("?")) pings.add(Integer.parseInt(shown));
				double[] result = {-1};
				String[] reason = {null};
				onMain(mc, () -> {
					if (!missing(mc)) reason[0] = why(mc);
					if (missing(mc)) {
						RECENT.clear();
						swungAt = 0;
						long t0 = System.nanoTime();
						KeyMapping.click(attackKey(mc));
						result[0] = t0;
						reason[0] = "key " + attackKey(mc) + " same as built " + attackKey(mc).equals(InputConstants.Type.MOUSE.getOrCreate(0)) + ", count after click " + clicks(mc) + ", screen " + mc.gui.screen() + ", overlay " + mc.gui.overlay();
					}
					return null;
				});
				if (result[0] < 0) {
					skipped++;
					notClear++;
					if (notClear <= 3) notes.add("not clear: " + reason[0]);
					continue;
				}
				long end = System.nanoTime() + 600_000_000L;
				while (swungAt == 0 && System.nanoTime() < end) Thread.sleep(1);
				if (swungAt == 0) {
					skipped++;
					noSwing++;
					if (noSwing <= 3) {
						String later = onMain(mc, () -> "count now " + clicks(mc) + ", screen " + mc.gui.screen() + ", missTime " + missTime(mc));
						notes.add("clicked, no swing packet (" + reason[0] + "; " + later + "); sent since: " + RECENT.stream().distinct().toList());
					}
				} else delays.add((swungAt - result[0]) / 1e6);
			}
			notes.add("ping shown at end: " + latency(mc) + " ms, fps " + onMain(mc, mc::getFps));
			if (!pings.isEmpty()) {
				Collections.sort(pings);
				notes.add("ping shown during the test: min " + pings.get(0) + ", median " + pings.get(pings.size() / 2) + ", max " + pings.get(pings.size() - 1) + " ms");
			}
		} catch (InterruptedException e) {
			notes.add("interrupted");
		}
		write(mc, delays, skipped, notes);
		mc.execute(mc::stop);
	}

	private static String latency(Minecraft mc) {
		try {
			if (mc.getConnection() == null || mc.player == null) return "?";
			PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			return info == null ? "?" : String.valueOf(info.getLatency());
		} catch (RuntimeException e) {
			return "?";
		}
	}

	private static void write(Minecraft mc, List<Double> delays, int skipped, List<String> notes) {
		Collections.sort(delays);
		StringBuilder out = new StringBuilder();
		out.append("inputAtPress ").append(Features.INPUT_AT_PRESS.active() ? "on" : "off").append('\n');
		out.append("clicks timed ").append(delays.size()).append(", skipped ").append(skipped).append('\n');
		if (!delays.isEmpty()) {
			double sum = 0;
			for (double d : delays) sum += d;
			out.append(String.format("click to swing packet: mean %.1f ms, median %.1f, 90th %.1f, max %.1f, min %.1f%n",
					sum / delays.size(), delays.get(delays.size() / 2), delays.get((int) (delays.size() * 0.9)), delays.get(delays.size() - 1), delays.get(0)));
		}
		for (String note : notes) out.append(note).append('\n');
		try {
			Path file = mc.gameDirectory.toPath().resolve("afterburner").resolve("pingtest-" + (Features.INPUT_AT_PRESS.active() ? "on" : "off") + ".txt");
			Files.createDirectories(file.getParent());
			Files.writeString(file, out.toString());
		} catch (IOException e) {
			System.out.println("Couldn't write the ping test: " + e);
		}
		System.out.println("PINGTEST " + out.toString().replace("\n", " | "));
	}
}
