package com.afterburner.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.server.packs.repository.KnownPack;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

public final class RegistrySyncCache {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkRegistrySync");
	public static final boolean BYPASS = Boolean.getBoolean("afterburner.registrySyncBypass");
	public static final boolean STATS = CHECK || BYPASS || Boolean.getBoolean("afterburner.registrySyncStats");

	private static final AtomicLong VERSION = new AtomicLong();
	public static final AtomicLong HITS = new AtomicLong(), MISSES = new AtomicLong(), HIT_NANOS = new AtomicLong(), MISS_NANOS = new AtomicLong(),
			PACKETS_COMPARED = new AtomicLong(), DIFFERENT = new AtomicLong(), INVALIDATIONS = new AtomicLong();

	private record Entry(Object registries, long version, ConcurrentHashMap<Set<KnownPack>, List<Packet<?>>> packets) {
	}

	private static volatile @Nullable Entry current;

	static {
		if (STATS) {
			Runtime.getRuntime().addShutdownHook(new Thread(() -> LOGGER.info(
					"registrySyncCache final: {} hits ({} ms total), {} misses ({} ms total), {} invalidations, {} packets compared with a fresh build, {} different",
					HITS.get(), HIT_NANOS.get() / 1_000_000.0, MISSES.get(), MISS_NANOS.get() / 1_000_000.0, INVALIDATIONS.get(), PACKETS_COMPARED.get(), DIFFERENT.get())));
		}
	}

	private RegistrySyncCache() {
	}

	public static void invalidate() {
		VERSION.incrementAndGet();
	}

	public static void send(Object registries, Set<KnownPack> packs, Consumer<Packet<?>> connection, Consumer<Consumer<Packet<?>>> build) {
		long version = VERSION.get();
		Entry entry = current;
		if (entry == null || entry.registries != registries || entry.version != version) {
			entry = new Entry(registries, version, new ConcurrentHashMap<>());
			current = entry;
			INVALIDATIONS.incrementAndGet();
		}
		long start = System.nanoTime();
		List<Packet<?>> kept = BYPASS ? null : entry.packets.get(packs);
		if (kept != null) {
			if (CHECK) compare(kept, build);
			for (Packet<?> packet : kept) connection.accept(packet);
			HITS.incrementAndGet();
			HIT_NANOS.addAndGet(System.nanoTime() - start);
			return;
		}
		List<Packet<?>> built = new ArrayList<>();
		build.accept(packet -> {
			built.add(packet);
			connection.accept(packet);
		});
		if (VERSION.get() == version) entry.packets.put(packs, List.copyOf(built));
		MISSES.incrementAndGet();
		MISS_NANOS.addAndGet(System.nanoTime() - start);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void compare(List<Packet<?>> kept, Consumer<Consumer<Packet<?>>> build) {
		List<Packet<?>> fresh = new ArrayList<>();
		build.accept(fresh::add);
		ProtocolInfo info = ConfigurationProtocols.CLIENTBOUND;
		if (fresh.size() != kept.size()) {
			DIFFERENT.incrementAndGet();
			LOGGER.warn("registrySyncCache: {} packets kept, {} built fresh", kept.size(), fresh.size());
			return;
		}
		for (int i = 0; i < kept.size(); i++) {
			byte[] a = encode(info, kept.get(i)), b = encode(info, fresh.get(i));
			PACKETS_COMPARED.incrementAndGet();
			if (!Arrays.equals(a, b) && DIFFERENT.incrementAndGet() == 1) {
				LOGGER.warn("registrySyncCache: kept packet {} ({}) differs from a fresh build ({} vs {} bytes)", i, kept.get(i).getClass().getSimpleName(), a.length, b.length);
			}
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static byte[] encode(ProtocolInfo info, Packet<?> packet) {
		ByteBuf buf = Unpooled.buffer();
		try {
			info.codec().encode(buf, packet);
			byte[] out = new byte[buf.readableBytes()];
			buf.readBytes(out);
			return out;
		} finally {
			buf.release();
		}
	}
}
