package com.afterburner.advancement;

import com.afterburner.Afterburner;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.advancements.criterion.InventoryChangeTrigger;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

public final class InventoryTriggerIndex {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkInventoryTrigger");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();

	private final CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>[] listeners;
	private final InventoryChangeTrigger.TriggerInstance[] instances;
	private final byte[] kind;
	private final boolean[] hasSlots;
	private final int[] base;
	private final Map<Item, int[]> bucket = new IdentityHashMap<>();
	private final Map<Item, int[]> candidates = new IdentityHashMap<>();
	public final Object source;
	public final int version;

	@SuppressWarnings("unchecked")
	public InventoryTriggerIndex(Set<CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>> set, int version) {
		this.source = set;
		this.version = version;
		int n = set.size();
		listeners = new CriterionTrigger.Listener[n];
		instances = new InventoryChangeTrigger.TriggerInstance[n];
		kind = new byte[n];
		hasSlots = new boolean[n];
		int i = 0;
		for (CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance> listener : set) {
			listeners[i] = listener;
			instances[i] = listener.trigger();
			i++;
		}
		int[] baseTmp = new int[n];
		int baseCount = 0;
		Map<Item, List<Integer>> byItem = new IdentityHashMap<>();
		for (i = 0; i < n; i++) {
			InventoryChangeTrigger.TriggerInstance t = instances[i];
			hasSlots[i] = !t.slots().equals(InventoryChangeTrigger.TriggerInstance.Slots.ANY);
			List<ItemPredicate> items = t.items();
			if (items.isEmpty()) {
				kind[i] = 0;
				baseTmp[baseCount++] = i;
			} else if (items.size() != 1) {
				kind[i] = 2;
				baseTmp[baseCount++] = i;
			} else {
				kind[i] = 1;
				List<Item> waits = waitsFor(items.get(0));
				if (waits == null) {
					baseTmp[baseCount++] = i;
				} else {
					for (Item item : waits) {
						List<Integer> list = byItem.computeIfAbsent(item, k -> new ArrayList<>());
						if (list.isEmpty() || list.get(list.size() - 1) != i) list.add(i);
					}
				}
			}
		}
		base = Arrays.copyOf(baseTmp, baseCount);
		for (Map.Entry<Item, List<Integer>> e : byItem.entrySet()) {
			bucket.put(e.getKey(), e.getValue().stream().mapToInt(Integer::intValue).toArray());
		}
	}

	private static List<Item> waitsFor(ItemPredicate predicate) {
		if (predicate.items().isEmpty()) return null;
		HolderSet<Item> set = predicate.items().get();
		if (!(set instanceof HolderSet.Direct<Item>)) return null;
		List<Item> out = new ArrayList<>();
		for (Holder<Item> holder : set) {
			if (!(holder instanceof Holder.Reference<Item> ref)) return null;
			out.add(ref.value());
		}
		return out;
	}

	public int size() {
		return listeners.length;
	}

	private int[] candidatesFor(Item item) {
		int[] found = candidates.get(item);
		if (found != null) return found;
		int[] extra = bucket.get(item);
		if (extra == null) {
			found = base;
		} else {
			found = new int[base.length + extra.length];
			int a = 0, b = 0, o = 0;
			while (a < base.length && b < extra.length) found[o++] = base[a] < extra[b] ? base[a++] : extra[b++];
			while (a < base.length) found[o++] = base[a++];
			while (b < extra.length) found[o++] = extra[b++];
		}
		candidates.put(item, found);
		return found;
	}

	private static final class Counts {
		final Inventory inventory;
		boolean done;
		int full, empty, occupied;

		Counts(Inventory inventory) {
			this.inventory = inventory;
		}

		void compute() {
			if (done) return;
			done = true;
			int size = inventory.getContainerSize();
			for (int slot = 0; slot < size; slot++) {
				ItemStack stack = inventory.getItem(slot);
				if (stack.isEmpty()) {
					empty++;
				} else {
					occupied++;
					if (stack.getCount() >= stack.getMaxStackSize()) full++;
				}
			}
		}
	}

	public List<CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>> collect(Inventory inventory, ItemStack changed, Supplier<LootContext> context) {
		int[] list = changed.isEmpty() ? base : candidatesFor(changed.getItem());
		List<CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>> matched = null;
		Counts counts = null;
		LootContext loot = null;
		for (int index : list) {
			InventoryChangeTrigger.TriggerInstance t = instances[index];
			if (hasSlots[index]) {
				if (counts == null) counts = new Counts(inventory);
				counts.compute();
				if (!t.slots().matches(counts.full, counts.empty, counts.occupied)) continue;
			}
			switch (kind[index]) {
				case 0 -> { }
				case 1 -> {
					if (changed.isEmpty() || !t.items().get(0).test(changed)) continue;
				}
				default -> {
					if (!allFound(t.items(), inventory)) continue;
				}
			}
			if (t.player().isPresent()) {
				if (loot == null) loot = context.get();
				if (!t.player().get().matches(loot)) continue;
			}
			if (matched == null) matched = new ArrayList<>();
			matched.add(listeners[index]);
		}
		return matched == null ? List.of() : matched;
	}

	private static boolean allFound(List<ItemPredicate> items, Inventory inventory) {
		int count = inventory.getContainerSize();
		for (ItemPredicate predicate : items) {
			boolean found = false;
			for (int slot = 0; slot < count; slot++) {
				ItemStack stack = inventory.getItem(slot);
				if (!stack.isEmpty() && predicate.test(stack)) {
					found = true;
					break;
				}
			}
			if (!found) return false;
		}
		return true;
	}

	public static List<CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>> vanilla(
			Set<CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>> set, Inventory inventory, ItemStack changed, Supplier<LootContext> context) {
		int full = 0, empty = 0, occupied = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty()) {
				empty++;
			} else {
				occupied++;
				if (stack.getCount() >= stack.getMaxStackSize()) full++;
			}
		}
		LootContext loot = context.get();
		List<CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance>> matched = null;
		for (CriterionTrigger.Listener<InventoryChangeTrigger.TriggerInstance> listener : set) {
			InventoryChangeTrigger.TriggerInstance value = listener.trigger();
			if (value.matches(inventory, changed, full, empty, occupied)) {
				var predicate = value.player();
				if (predicate.isEmpty() || predicate.get().matches(loot)) {
					if (matched == null) matched = new ArrayList<>();
					matched.add(listener);
				}
			}
		}
		return matched == null ? List.of() : matched;
	}

	public static void check(List<?> ours, List<?> theirs) {
		long n = CHECKED.incrementAndGet();
		if (!sameListeners(ours, theirs) && DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Inventory trigger check failed: ours {}, vanilla {}", ours, theirs);
		}
		if (n % 20000 == 0) Afterburner.LOGGER.info(summary());
	}

	private static boolean sameListeners(List<?> a, List<?> b) {
		if (a.size() != b.size()) return false;
		for (int i = 0; i < a.size(); i++) {
			if (a.get(i) != b.get(i)) return false;
		}
		return true;
	}

	public static String summary() {
		return "inventory trigger check: " + String.format("%,d", CHECKED.get()) + " compared, " + DIFFERENT.get() + " different";
	}
}
