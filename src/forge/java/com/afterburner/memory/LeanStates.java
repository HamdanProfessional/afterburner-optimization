package com.afterburner.memory;

import com.afterburner.mixin.memory.StateHolderAccessor;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class LeanStates {
	private LeanStates() {
	}

	public static void share(List<?> states) {
		if (states.size() < 2) return;
		Object[] keys = ((StateHolderAccessor) states.get(0)).afterburner$values().keySet().toArray();
		if (keys.length == 0) return;
		for (Object state : states) {
			StateHolderAccessor holder = (StateHolderAccessor) state;
			if (!sameKeys(holder.afterburner$values(), keys)) return;
			Map<Property<?>, Object[]> neighbours = holder.afterburner$neighbours();
			if (!(neighbours instanceof Reference2ObjectArrayMap) || !sameKeys(neighbours, keys)) return;
		}
		Map<List<Object>, Object[]> shared = new HashMap<>();
		for (Object state : states) {
			StateHolderAccessor holder = (StateHolderAccessor) state;
			Map<Property<?>, Object[]> oldNeighbours = holder.afterburner$neighbours();
			Object[] values = new Object[keys.length];
			Object[] neighbours = new Object[keys.length];
			int i = 0;
			for (Comparable<?> value : holder.afterburner$values().values()) {
				Object[] each = oldNeighbours.get(keys[i]);
				values[i] = value;
				neighbours[i++] = shared.computeIfAbsent(Arrays.asList(each), list -> each);
			}
			holder.afterburner$values(new Reference2ObjectArrayMap<>(keys, values));
			holder.afterburner$neighbours(new Reference2ObjectArrayMap<>(keys, neighbours));
		}
	}

	private static boolean sameKeys(Map<?, ?> map, Object[] keys) {
		if (map.size() != keys.length) return false;
		int i = 0;
		for (Object key : map.keySet()) {
			if (key != keys[i++]) return false;
		}
		return true;
	}
}
