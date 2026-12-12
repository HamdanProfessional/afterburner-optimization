package com.afterburner.entity;

import com.afterburner.Checks;
import com.afterburner.mixin.entity.SorterAccessor;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAINearestAttackableTarget;

public final class NearestFirst {
	private NearestFirst() {
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void nearestFirst(List list, Comparator comparator) {
		if (comparator == null || comparator.getClass() != EntityAINearestAttackableTarget.Sorter.class) {
			Collections.sort(list, comparator);
			return;
		}
		Entity from = ((SorterAccessor) comparator).ab$entity();
		Object game = null;
		if (Checks.NEAREST.on && !list.isEmpty()) {
			List copy = new ArrayList(list);
			Collections.sort(copy, comparator);
			game = copy.get(0);
		}
		nearestFirst((List<Entity>) list, e -> from.getDistanceSq(e));
		if (game != null) Checks.NEAREST.count(game == list.get(0), from + " picked " + list.get(0) + ", the game " + game);
	}

	static <T> void nearestFirst(List<T> list, ToDoubleFunction<? super T> distance) {
		int size = list.size();
		if (size < 2) return;
		int best = 0;
		double bestDistance = distance.applyAsDouble(list.get(0));
		for (int i = 1; i < size; i++) {
			double d = distance.applyAsDouble(list.get(i));
			if (d < bestDistance) {
				best = i;
				bestDistance = d;
			}
		}
		if (best != 0) Collections.swap(list, 0, best);
	}
}
