package com.afterburner.client.render;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.lighting.LevelLightEngine;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public interface LightMemo {
	boolean CHECK = Boolean.getBoolean("afterburner.checkLight");
	Queue<LightMemo> ALL = new ConcurrentLinkedQueue<>();

	void afterburner$anchor(SectionPos section, LevelLightEngine engine);

	long[] afterburner$stats();

	void afterburner$resetStats();

	static void reset() {
		for (LightMemo memo : ALL) memo.afterburner$resetStats();
	}

	static String summary() {
		long lookups = 0, remembered = 0, checked = 0, wrong = 0, refs = 0, refChecked = 0, refWrong = 0, races = 0;
		for (LightMemo memo : ALL) {
			long[] s = memo.afterburner$stats();
			lookups += s[0];
			remembered += s[1];
			checked += s[2];
			wrong += s[3];
			refs += s[4];
			refChecked += s[5];
			refWrong += s[6];
			races += s[7];
		}
		String line = "Smooth lighting: " + String.format("%,d", lookups) + " light lookups while building, "
				+ String.format("%.1f", lookups == 0 ? 0.0 : 100.0 * remembered / lookups) + "% remembered";
		if (refs > 0) line += "; " + String.format("%,d", refs) + " read from light references";
		if (CHECK) {
			line += "; check: " + String.format("%,d", checked) + " compared, " + wrong + " different";
			if (refs > 0) line += "; references: " + String.format("%,d", refChecked) + " compared, " + refWrong + " different, " + races + " different after a light swap (allowed)";
		}
		return line;
	}
}
