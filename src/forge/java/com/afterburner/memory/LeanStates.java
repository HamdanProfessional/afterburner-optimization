package com.afterburner.memory;

import com.afterburner.mixin.memory.StateHolderAccessor;
import com.google.common.collect.ArrayTable;
import com.google.common.collect.ImmutableTable;
import com.google.common.collect.Table;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LeanStates {
	private LeanStates() {
	}

	public static void share(List<?> states) {
		if (states.isEmpty()) return;
		Object[] keys = ((StateHolderAccessor) states.get(0)).afterburner$values().keySet().toArray();
		if (keys.length == 0) {
			for (Object state : states) {
				StateHolderAccessor holder = (StateHolderAccessor) state;
				if (holder.afterburner$neighbours() != null && holder.afterburner$neighbours().isEmpty()) holder.afterburner$neighbours(ImmutableTable.of());
			}
			return;
		}
		for (Object state : states) {
			StateHolderAccessor holder = (StateHolderAccessor) state;
			if (!sameKeys(holder.afterburner$values(), keys) || holder.afterburner$neighbours() == null) return;
		}
		List<Property<?>> rows = new ArrayList<>(keys.length);
		Set<Comparable<?>> columns = new LinkedHashSet<>();
		for (Object key : keys) {
			Property<?> property = (Property<?>) key;
			rows.add(property);
			columns.addAll(property.getPossibleValues());
		}
		ArrayTable<Property<?>, Comparable<?>, Object> shape = ArrayTable.create(rows, columns);
		for (Object state : states) {
			StateHolderAccessor holder = (StateHolderAccessor) state;
			Object[] values = holder.afterburner$values().values().toArray();
			ArrayTable<Property<?>, Comparable<?>, Object> neighbours = ArrayTable.create(shape);
			for (Table.Cell<Property<?>, Comparable<?>, Object> cell : holder.afterburner$neighbours().cellSet()) {
				neighbours.put(cell.getRowKey(), cell.getColumnKey(), cell.getValue());
			}
			holder.afterburner$values(new Reference2ObjectArrayMap<>(keys, values));
			holder.afterburner$neighbours(neighbours);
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
