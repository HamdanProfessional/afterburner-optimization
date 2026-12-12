package com.afterburner.explosion;

import com.afterburner.Afterburner;
import com.afterburner.mixin.explosion.XaStackCollectorAccessor;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

public final class ExplosionDrops {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkExplosionDrops");
	private static final AtomicLong EXPLOSIONS = new AtomicLong();
	private static final AtomicLong DROPS = new AtomicLong();
	private static final AtomicLong WRONG = new AtomicLong();
	public static @Nullable ExplosionDrops current;

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> Afterburner.LOGGER.info(summary()), "afterburner-drops-check"));
	}

	public final @Nullable ExplosionDrops outer;
	private @Nullable List<Object> stacks;
	private boolean plain;
	private final HashMap<Kind, ObjectArrayList<Object>> open = new HashMap<>();
	private final List<Object> shadow = new ObjectArrayList<>();

	public ExplosionDrops(@Nullable ExplosionDrops outer) {
		this.outer = outer;
	}

	@SuppressWarnings("unchecked")
	public boolean serves(List<?> list, ItemStack stack) {
		if (plain) return false;
		if (stacks == null) {
			if (!list.isEmpty()) {
				plain = true;
				return false;
			}
			stacks = (List<Object>) list;
		}
		if (stacks != list || stack.isEmpty()) {
			plain = true;
			return false;
		}
		return true;
	}

	private record Kind(ItemStack stack) {
		@Override
		public boolean equals(Object o) {
			return o instanceof Kind k && ItemStack.isSameItemSameComponents(stack, k.stack);
		}

		@Override
		public int hashCode() {
			return ItemStack.hashItemAndComponents(stack);
		}
	}

	public void add(Adder add, ItemStack stack, BlockPos pos) {
		Kind kind = new Kind(stack.copyWithCount(1));
		ObjectArrayList<Object> mine = open.get(kind);
		if (mine == null) {
			mine = new ObjectArrayList<>();
			open.put(kind, mine);
		}
		ItemStack copy = CHECK ? stack.copy() : null;
		int before = mine.size();
		add.add(mine, stack, pos);
		if (mine.size() > before) stacks.add(mine.get(before));
		int cap = Math.min(stack.getMaxStackSize(), 16);
		mine.removeIf(c -> ((XaStackCollectorAccessor) c).afterburner$stack().getCount() == cap);
		if (CHECK) {
			add.add(shadow, copy, pos);
			DROPS.incrementAndGet();
			if (copy.getCount() != stack.getCount() && WRONG.incrementAndGet() <= 20) {
				Afterburner.LOGGER.error("Explosion drops check failed: {} left of a drop, vanilla {}", stack.getCount(), copy.getCount());
			}
		}
	}

	public void finish() {
		if (!CHECK || stacks == null) return;
		EXPLOSIONS.incrementAndGet();
		boolean same = stacks.size() == shadow.size();
		for (int i = 0; same && i < stacks.size(); i++) {
			XaStackCollectorAccessor a = (XaStackCollectorAccessor) stacks.get(i), b = (XaStackCollectorAccessor) shadow.get(i);
			ItemStack sa = a.afterburner$stack(), sb = b.afterburner$stack();
			same = a.afterburner$pos().equals(b.afterburner$pos()) && sa.getCount() == sb.getCount() && ItemStack.isSameItemSameComponents(sa, sb);
		}
		if (!same && WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Explosion drops check failed: {} stacks, vanilla {}", stacks.size(), shadow.size());
		}
		if (EXPLOSIONS.get() % 50 == 0) Afterburner.LOGGER.info(summary());
	}

	public static String summary() {
		return "Explosion drops check: " + String.format("%,d", EXPLOSIONS.get()) + " explosions, " + String.format("%,d", DROPS.get()) + " drops compared, " + WRONG.get() + " different";
	}

	@FunctionalInterface
	public interface Adder {
		void add(List<Object> collectors, ItemStack stack, BlockPos pos);
	}
}
