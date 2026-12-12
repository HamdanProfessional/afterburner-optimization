package com.afterburner.client.render;

import net.minecraft.core.SectionPos;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public interface LightMemo {
	boolean CHECK = Boolean.getBoolean("afterburner.checkLight");
	Queue<LightMemo> ALL = new ConcurrentLinkedQueue<>();

	void afterburner$anchor(SectionPos section);

	long[] afterburner$stats();

	void afterburner$resetStats();

	static void reset() {
		for (LightMemo memo : ALL) memo.afterburner$resetStats();
	}

	static String summary() {
		long lookups = 0, remembered = 0, checked = 0, wrong = 0;
		for (LightMemo memo : ALL) {
			long[] s = memo.afterburner$stats();
			lookups += s[0];
			remembered += s[1];
			checked += s[2];
			wrong += s[3];
		}
		String line = "Smooth lighting: " + String.format("%,d", lookups) + " light lookups while building, "
				+ String.format("%.1f", lookups == 0 ? 0.0 : 100.0 * remembered / lookups) + "% remembered";
		if (CHECK) line += "; check: " + String.format("%,d", checked) + " compared, " + wrong + " different";
		return line;
	}
}
