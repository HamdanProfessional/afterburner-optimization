package com.afterburner.worldgen;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.NoSuchElementException;

public final class ScratchLinkedList<E> extends LinkedList<E> {
	private static final long serialVersionUID = 1L;
	private transient Object[] items = new Object[8];
	private transient int itemCount;
	private transient boolean walking;
	private transient Walk<E> walk;

	@Override
	public boolean add(E element) {
		boolean added = super.add(element);
		if (itemCount == items.length) items = Arrays.copyOf(items, itemCount * 2);
		items[itemCount++] = element;
		return added;
	}

	@Override
	public Iterator<E> iterator() {
		if (walking || itemCount != size()) return super.iterator();
		if (AllocCheck.CHECK) AllocCheck.note(AllocCheck.GEODE, java.util.Arrays.equals(super.toArray(), Arrays.copyOf(items, itemCount)), "list of " + itemCount);
		Walk<E> w = walk;
		if (w == null) walk = w = new Walk<>(this);
		w.position = 0;
		walking = true;
		return w;
	}

	private static final class Walk<E> implements Iterator<E> {
		private final ScratchLinkedList<E> list;
		int position;

		Walk(ScratchLinkedList<E> list) {
			this.list = list;
		}

		@Override
		public boolean hasNext() {
			if (position < list.itemCount) return true;
			list.walking = false;
			return false;
		}

		@SuppressWarnings("unchecked")
		@Override
		public E next() {
			if (position >= list.itemCount) {
				list.walking = false;
				throw new NoSuchElementException();
			}
			return (E) list.items[position++];
		}
	}
}
