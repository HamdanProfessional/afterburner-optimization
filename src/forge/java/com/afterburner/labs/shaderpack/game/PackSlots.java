package com.afterburner.labs.shaderpack.game;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;

final class PackSlots {
	private final Object2IntOpenHashMap<String> slots = new Object2IntOpenHashMap<>();
	private final List<String> names = new ArrayList<>();

	PackSlots() {
		this.slots.defaultReturnValue(-1);
	}

	int slot(String name) {
		int s = this.slots.getInt(name);
		if (s < 0) {
			s = this.names.size();
			this.slots.put(name, s);
			this.names.add(name);
		}
		return s;
	}

	String name(int slot) {
		return this.names.get(slot);
	}

	int size() {
		return this.names.size();
	}

	static int unit(int slot) {
		return Gl.FIRST_UNIT + slot;
	}

	static boolean fits(int slot) {
		return unit(slot) < Gl.units();
	}
}
