package com.afterburner.network;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.BitSet;
import java.util.concurrent.atomic.AtomicLong;

public final class LightResend {
	private static final byte[] EMPTY = new byte[0];
	public static final boolean CHECK = Boolean.getBoolean("afterburner.lightResendCheck");
	public static final boolean COUNT_ONLY = Boolean.getBoolean("afterburner.lightResendCount");
	public static final AtomicLong SECTIONS = new AtomicLong(), SAME = new AtomicLong(), FIRST = new AtomicLong(), DIFFERENT = new AtomicLong(),
			SAME_BYTES = new AtomicLong(), SENT_BYTES = new AtomicLong(), PACKETS = new AtomicLong(), EMPTIED = new AtomicLong(), FORGOTTEN = new AtomicLong(),
			NANOS = new AtomicLong();

	static {
		if (COUNT_ONLY || Boolean.getBoolean("afterburner.lightResendLog")) {
			Runtime.getRuntime().addShutdownHook(new Thread(() -> org.slf4j.LoggerFactory.getLogger("afterburner").info(
					"lightResend final ({}): {} light sections in {} packets: {} same as last sent ({} bytes), {} first time, {} different ({} bytes); {} packets would be empty; "
							+ "{} times the kept layers were forgotten; {} ms in the compare",
					COUNT_ONLY ? "count only" : "dropping", SECTIONS.get(), PACKETS.get(), SAME.get(), SAME_BYTES.get(), FIRST.get(), DIFFERENT.get(), SENT_BYTES.get(),
					EMPTIED.get(), FORGOTTEN.get(), NANOS.get() / 1_000_000)));
		}
	}

	public interface Kept {
		byte @Nullable [][] afterburner$keptSky();

		byte @Nullable [][] afterburner$keptBlock();

		void afterburner$setKept(byte @Nullable [][] sky, byte @Nullable [][] block);
	}

	private LightResend() {
	}

	public static void forget(@Nullable Kept kept) {
		if (kept == null) return;
		if (kept.afterburner$keptSky() != null || kept.afterburner$keptBlock() != null) {
			kept.afterburner$setKept(null, null);
			FORGOTTEN.incrementAndGet();
		}
	}

	public static boolean filter(Kept kept, ChunkPos pos, LevelLightEngine engine, BitSet sky, BitSet block) {
		long t0 = System.nanoTime();
		int count = engine.getLightSectionCount();
		byte[][] keptSky = kept.afterburner$keptSky(), keptBlock = kept.afterburner$keptBlock();
		if (keptSky == null) keptSky = new byte[count][];
		if (keptBlock == null) keptBlock = new byte[count][];
		PACKETS.incrementAndGet();
		int left = layer(engine, pos, LightLayer.SKY, sky, keptSky) + layer(engine, pos, LightLayer.BLOCK, block, keptBlock);
		kept.afterburner$setKept(keptSky, keptBlock);
		NANOS.addAndGet(System.nanoTime() - t0);
		if (left == 0) EMPTIED.incrementAndGet();
		return left == 0 && !COUNT_ONLY;
	}

	private static int layer(LevelLightEngine engine, ChunkPos pos, LightLayer which, BitSet bits, byte[][] kept) {
		int min = engine.getMinLightSection(), left = 0;
		for (int i = bits.nextSetBit(0); i >= 0 && i < kept.length; i = bits.nextSetBit(i + 1)) {
			DataLayer data = engine.getLayerListener(which).getDataLayerData(SectionPos.of(pos, min + i));
			if (data == null) {
				kept[i] = null;
				left++;
				continue;
			}
			SECTIONS.incrementAndGet();
			byte[] now = data.isEmpty() ? EMPTY : data.copy().getData();
			byte[] before = kept[i];
			if (before == null) {
				FIRST.incrementAndGet();
				SENT_BYTES.addAndGet(now.length);
			} else if (before == now || Arrays.equals(before, now)) {
				SAME.incrementAndGet();
				SAME_BYTES.addAndGet(now.length == 0 ? 0 : 2048);
				if (!COUNT_ONLY) bits.clear(i);
				continue;
			} else {
				DIFFERENT.incrementAndGet();
				SENT_BYTES.addAndGet(now.length);
			}
			kept[i] = now;
			left++;
		}
		return left;
	}
}
