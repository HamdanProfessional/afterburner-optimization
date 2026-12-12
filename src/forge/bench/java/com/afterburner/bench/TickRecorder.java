package com.afterburner.bench;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class TickRecorder {
	private static final List<Session> SESSIONS = new CopyOnWriteArrayList<>();
	private static long tickStart;

	private TickRecorder() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Pre event) -> tickStart = System.nanoTime());
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> {
			if (SESSIONS.isEmpty()) return;
			long now = System.nanoTime();
			for (Session s : SESSIONS) s.add(tickStart, now);
		});
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> SESSIONS.clear());
	}

	public static Session start(int seconds, Consumer<Session> onDone) {
		return open(System.nanoTime() + seconds * 1_000_000_000L, onDone);
	}

	public static Session start() {
		return open(Long.MAX_VALUE, null);
	}

	private static Session open(long end, Consumer<Session> onDone) {
		Session s = new Session(end, onDone);
		SESSIONS.add(s);
		return s;
	}

	public static boolean recording() {
		return SESSIONS.stream().anyMatch(s -> s.onDone != null);
	}

	public static final class Session {
		private final LongArrayList ticks = new LongArrayList();
		private final long start = System.nanoTime();
		private final long end;
		private final Consumer<Session> onDone;
		private long stoppedAt;
		private long firstTickStart;
		private long lastTickStart;

		private Session(long end, Consumer<Session> onDone) {
			this.end = end;
			this.onDone = onDone;
		}

		private synchronized void add(long tickStart, long now) {
			if (stoppedAt != 0 || tickStart < start) return;
			if (firstTickStart == 0) firstTickStart = tickStart;
			lastTickStart = tickStart;
			ticks.add(now - tickStart);
			if (now >= end) {
				stop();
				if (onDone != null) onDone.accept(this);
			}
		}

		public synchronized long[] stop() {
			if (stoppedAt == 0) {
				stoppedAt = System.nanoTime();
				SESSIONS.remove(this);
			}
			return ticks.toLongArray();
		}

		public synchronized long[] ticks() {
			return ticks.toLongArray();
		}

		public synchronized double seconds() {
			return ((stoppedAt != 0 ? stoppedAt : System.nanoTime()) - start) / 1e9;
		}

		public synchronized double tps() {
			return ticks.size() < 2 ? 0 : (ticks.size() - 1) / ((lastTickStart - firstTickStart) / 1e9);
		}
	}
}
