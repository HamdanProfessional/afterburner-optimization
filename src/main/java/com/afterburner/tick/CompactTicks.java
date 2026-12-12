package com.afterburner.tick;

import net.minecraft.core.BlockPos;
import net.minecraft.world.ticks.SavedTick;
import net.minecraft.world.ticks.ScheduledTick;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

public final class CompactTicks<T> {
	private static final ScheduledTick<?>[] NONE = new ScheduledTick<?>[0];
	private static final Comparator<ScheduledTick<?>> BY_SUB_TICK = Comparator.comparingLong(ScheduledTick::subTickOrder);
	private static final long K1 = 0x9E3779B97F4A7C15L, K2 = 0xC2B2AE3D27D4EB4FL, K3 = 0x165667B19E3779F9L;

	private ScheduledTick<T>[] heap = cast(NONE);
	private int size;
	private long[] xz;
	private int[] ys;
	private Object[] types;
	private int used, mask;

	@SuppressWarnings("unchecked")
	private static <T> ScheduledTick<T>[] cast(ScheduledTick<?>[] a) {
		return (ScheduledTick<T>[]) a;
	}

	private static int cmp(ScheduledTick<?> a, ScheduledTick<?> b) {
		int c = Long.compare(a.triggerTick(), b.triggerTick());
		if (c != 0) return c;
		c = a.priority().compareTo(b.priority());
		return c != 0 ? c : Long.compare(a.subTickOrder(), b.subTickOrder());
	}

	private static long xz(int x, int z) {
		return (long) x << 32 | (z & 0xFFFFFFFFL);
	}

	private int slot(long xz, int y, Object type) {
		long h = xz * K1 ^ (long) y * K2 ^ (long) type.hashCode() * K3;
		h ^= h >>> 29;
		h *= K1;
		return (int) (h >>> 32) & mask;
	}

	public boolean has(BlockPos pos, Object type) {
		if (used == 0) return false;
		return find(xz(pos.getX(), pos.getZ()), pos.getY(), type) >= 0;
	}

	private int find(long k, int y, Object type) {
		int i = slot(k, y, type);
		Object t;
		while ((t = types[i]) != null) {
			if (t == type && xz[i] == k && ys[i] == y) return i;
			i = i + 1 & mask;
		}
		return -1;
	}

	public boolean addKey(BlockPos pos, Object type) {
		if (types == null) {
			xz = new long[8];
			ys = new int[8];
			types = new Object[8];
			mask = 7;
		} else if ((used + 1) * 2 > types.length) {
			grow();
		}
		long k = xz(pos.getX(), pos.getZ());
		int y = pos.getY();
		int i = slot(k, y, type);
		Object t;
		while ((t = types[i]) != null) {
			if (t == type && xz[i] == k && ys[i] == y) return false;
			i = i + 1 & mask;
		}
		xz[i] = k;
		ys[i] = y;
		types[i] = type;
		used++;
		return true;
	}

	private void grow() {
		long[] oldXz = xz;
		int[] oldYs = ys;
		Object[] oldTypes = types;
		int n = oldTypes.length * 2;
		xz = new long[n];
		ys = new int[n];
		types = new Object[n];
		mask = n - 1;
		for (int j = 0; j < oldTypes.length; j++) {
			Object type = oldTypes[j];
			if (type == null) continue;
			int i = slot(oldXz[j], oldYs[j], type);
			while (types[i] != null) i = i + 1 & mask;
			xz[i] = oldXz[j];
			ys[i] = oldYs[j];
			types[i] = type;
		}
	}

	public void removeKey(BlockPos pos, Object type) {
		if (used == 0) return;
		int i = find(xz(pos.getX(), pos.getZ()), pos.getY(), type);
		if (i < 0) return;
		int j = i;
		while (true) {
			j = j + 1 & mask;
			Object t = types[j];
			if (t == null) break;
			int ideal = slot(xz[j], ys[j], t);
			boolean stays = i <= j ? (ideal > i && ideal <= j) : (ideal > i || ideal <= j);
			if (!stays) {
				xz[i] = xz[j];
				ys[i] = ys[j];
				types[i] = t;
				i = j;
			}
		}
		types[i] = null;
		used--;
	}

	public int keys() {
		return used;
	}

	public int size() {
		return size;
	}

	public ScheduledTick<T> peek() {
		return size == 0 ? null : heap[0];
	}

	public void offer(ScheduledTick<T> e) {
		int i = size;
		if (i >= heap.length) heap = Arrays.copyOf(heap, heap.length < 64 ? heap.length + 2 + heap.length : heap.length + (heap.length >> 1));
		size = i + 1;
		if (i == 0) heap[0] = e;
		else siftUp(i, e);
	}

	public ScheduledTick<T> poll() {
		if (size == 0) return null;
		ScheduledTick<T>[] q = heap;
		ScheduledTick<T> result = q[0];
		int n = --size;
		ScheduledTick<T> x = q[n];
		q[n] = null;
		if (n > 0) siftDown(0, x, n);
		removeKey(result.pos(), result.type());
		return result;
	}

	private void siftUp(int k, ScheduledTick<T> x) {
		ScheduledTick<T>[] q = heap;
		while (k > 0) {
			int parent = k - 1 >>> 1;
			ScheduledTick<T> e = q[parent];
			if (cmp(x, e) >= 0) break;
			q[k] = e;
			k = parent;
		}
		q[k] = x;
	}

	private void siftDown(int k, ScheduledTick<T> x, int n) {
		ScheduledTick<T>[] q = heap;
		int half = n >>> 1;
		while (k < half) {
			int child = 2 * k + 1;
			ScheduledTick<T> c = q[child];
			int right = child + 1;
			if (right < n && cmp(c, q[right]) > 0) c = q[child = right];
			if (cmp(x, c) <= 0) break;
			q[k] = c;
			k = child;
		}
		q[k] = x;
	}

	private ScheduledTick<T> removeAt(int i) {
		ScheduledTick<T>[] q = heap;
		int s = --size;
		if (s == i) {
			q[i] = null;
		} else {
			ScheduledTick<T> moved = q[s];
			q[s] = null;
			siftDown(i, moved, s);
			if (q[i] == moved) {
				siftUp(i, moved);
				if (q[i] != moved) return moved;
			}
		}
		return null;
	}

	public void removeIf(Predicate<ScheduledTick<T>> test) {
		int cursor = 0;
		ArrayList<ScheduledTick<T>> forgetMeNot = null;
		int fmIndex = 0;
		while (true) {
			ScheduledTick<T> tick;
			int lastRet;
			if (cursor < size) {
				lastRet = cursor;
				tick = heap[cursor++];
			} else if (forgetMeNot != null && fmIndex < forgetMeNot.size()) {
				lastRet = -1;
				tick = forgetMeNot.get(fmIndex++);
			} else {
				break;
			}
			if (!test.test(tick)) continue;
			if (lastRet != -1) {
				ScheduledTick<T> moved = removeAt(lastRet);
				if (moved == null) {
					cursor--;
				} else {
					if (forgetMeNot == null) forgetMeNot = new ArrayList<>();
					forgetMeNot.add(moved);
				}
			} else {
				for (int i = 0; i < size; i++) {
					if (tick == heap[i]) {
						removeAt(i);
						break;
					}
				}
			}
			removeKey(tick.pos(), tick.type());
		}
	}

	public Stream<ScheduledTick<T>> stream() {
		return Arrays.stream(heap, 0, size);
	}

	public List<SavedTick<T>> pack(List<SavedTick<T>> pending, long currentTick) {
		List<SavedTick<T>> ticks = new ArrayList<>(size);
		if (pending != null) ticks.addAll(pending);
		List<ScheduledTick<T>> sorted = new ArrayList<>(size);
		for (int i = 0; i < size; i++) sorted.add(heap[i]);
		sorted.sort(BY_SUB_TICK);
		for (int i = 0, n = sorted.size(); i < n; i++) ticks.add(sorted.get(i).toSavedTick(currentTick));
		return ticks;
	}
}
