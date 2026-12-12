package com.afterburner.tick;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.NoSuchElementException;

public final class TickerCleanup<T> implements Iterator<T> {
	private final ArrayList<T> list;
	private int read, write;
	private @Nullable T last;
	private boolean done;

	public TickerCleanup(ArrayList<T> list) {
		this.list = list;
	}

	@Override
	public boolean hasNext() {
		if (read < list.size()) return true;
		finish();
		return false;
	}

	@Override
	public T next() {
		keepLast();
		if (read >= list.size()) throw new NoSuchElementException();
		T next = list.get(read++);
		last = next;
		return next;
	}

	@Override
	public void remove() {
		if (last == null) throw new IllegalStateException();
		last = null;
	}

	private void keepLast() {
		T kept = last;
		if (kept == null) return;
		last = null;
		if (write != read - 1) list.set(write, kept);
		write++;
	}

	private void finish() {
		if (done) return;
		done = true;
		keepLast();
		if (write < list.size()) list.subList(write, list.size()).clear();
	}

	public boolean done() {
		return done;
	}

	public void abandon() {
		if (done) return;
		done = true;
		keepLast();
		if (write < read) list.subList(write, read).clear();
	}
}
