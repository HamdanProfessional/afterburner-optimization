package com.afterburner.ai;

import com.afterburner.Afterburner;
import net.minecraft.world.entity.LivingEntity;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.RandomAccess;
import java.util.Spliterator;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public final class LazyNearest extends AbstractList<LivingEntity> implements RandomAccess {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkNearestSort");
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong(), SORTED = new AtomicLong(), SCANS = new AtomicLong(), ENTERED = new AtomicLong();
	private static final int INSERTION = 40;

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("[afterburner] " + summary()), "afterburner-nearest-summary"));
	}

	private final ArrayList<LivingEntity> list;
	private double[] distances;
	private final List<LivingEntity> vanilla;

	public LazyNearest(ArrayList<LivingEntity> found, LivingEntity body) {
		this.list = found;
		int n = found.size();
		this.distances = new double[n];
		for (int i = 0; i < n; i++) distances[i] = body.distanceToSqr(found.get(i));
		SCANS.incrementAndGet();
		if (CHECK) {
			vanilla = new ArrayList<>(found);
			vanilla.sort(Comparator.comparingDouble(body::distanceToSqr));
		} else {
			vanilla = null;
		}
	}

	private void sorted() {
		double[] d = distances;
		if (d == null) return;
		distances = null;
		int n = d.length;
		SORTED.incrementAndGet();
		if (n <= INSERTION) {
			for (int i = 1; i < n; i++) {
				double key = d[i];
				LivingEntity entity = list.get(i);
				int j = i - 1;
				while (j >= 0 && Double.compare(d[j], key) > 0) {
					d[j + 1] = d[j];
					list.set(j + 1, list.get(j));
					j--;
				}
				d[j + 1] = key;
				list.set(j + 1, entity);
			}
		} else {
			Integer[] order = new Integer[n];
			for (int i = 0; i < n; i++) order[i] = i;
			Arrays.sort(order, (a, b) -> Double.compare(d[a], d[b]));
			LivingEntity[] copy = list.toArray(new LivingEntity[0]);
			for (int i = 0; i < n; i++) list.set(i, copy[order[i]]);
		}
		if (vanilla != null) {
			long checked = CHECKED.incrementAndGet();
			boolean same = vanilla.size() == n;
			for (int i = 0; same && i < n; i++) same = vanilla.get(i) == list.get(i);
			if (!same && DIFFERENT.incrementAndGet() <= 10) {
				Afterburner.LOGGER.error("Nearest sort check failed: vanilla {} lazy {}", vanilla, list);
			}
			if (checked % 1000 == 0) Afterburner.LOGGER.info("{}", summary());
		}
	}

	public static void entered() {
		if (ENTERED.incrementAndGet() == 1) Afterburner.LOGGER.info("Nearest sort check: the first scan");
	}

	public static String summary() {
		return "nearest sort check: " + String.format("%,d", CHECKED.get()) + " compared, " + DIFFERENT.get() + " different (" + String.format("%,d", SORTED.get())
				+ " sorted of " + String.format("%,d", SCANS.get()) + " scans of lists with 2 or more, " + String.format("%,d", ENTERED.get()) + " scans in all)";
	}

	private List<LivingEntity> read() {
		sorted();
		return list;
	}

	@Override
	public int size() {
		return list.size();
	}

	@Override
	public boolean isEmpty() {
		return list.isEmpty();
	}

	@Override
	public LivingEntity get(int index) {
		return read().get(index);
	}

	@Override
	public LivingEntity set(int index, LivingEntity element) {
		return read().set(index, element);
	}

	@Override
	public void add(int index, LivingEntity element) {
		read().add(index, element);
		modCount++;
	}

	@Override
	public LivingEntity remove(int index) {
		modCount++;
		return read().remove(index);
	}

	@Override
	public Iterator<LivingEntity> iterator() {
		return read().iterator();
	}

	@Override
	public ListIterator<LivingEntity> listIterator() {
		return read().listIterator();
	}

	@Override
	public ListIterator<LivingEntity> listIterator(int index) {
		return read().listIterator(index);
	}

	@Override
	public Spliterator<LivingEntity> spliterator() {
		return read().spliterator();
	}

	@Override
	public List<LivingEntity> subList(int from, int to) {
		return read().subList(from, to);
	}

	@Override
	public Object[] toArray() {
		return read().toArray();
	}

	@Override
	public <T> T[] toArray(T[] a) {
		return read().toArray(a);
	}

	@Override
	public void forEach(Consumer<? super LivingEntity> action) {
		read().forEach(action);
	}

	@Override
	public boolean removeIf(Predicate<? super LivingEntity> filter) {
		modCount++;
		return read().removeIf(filter);
	}

	@Override
	public void replaceAll(UnaryOperator<LivingEntity> operator) {
		read().replaceAll(operator);
	}

	@Override
	public void sort(Comparator<? super LivingEntity> c) {
		read().sort(c);
	}

	@Override
	public boolean contains(Object o) {
		return read().contains(o);
	}

	@Override
	public int indexOf(Object o) {
		return read().indexOf(o);
	}

	@Override
	public int lastIndexOf(Object o) {
		return read().lastIndexOf(o);
	}

	@Override
	public boolean containsAll(Collection<?> c) {
		return read().containsAll(c);
	}

	@Override
	public boolean equals(Object o) {
		return o == this || read().equals(o instanceof LazyNearest lazy ? lazy.read() : o);
	}

	@Override
	public int hashCode() {
		return read().hashCode();
	}

	@Override
	public String toString() {
		return read().toString();
	}

	@Override
	public void clear() {
		distances = null;
		modCount++;
		list.clear();
	}
}
