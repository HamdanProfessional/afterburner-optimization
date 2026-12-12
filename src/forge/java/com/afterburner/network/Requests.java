package com.afterburner.network;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Requests<T> {
	private record Entry<T>(T value, long at) {
	}

	private final Map<Long, Entry<T>> map = new ConcurrentHashMap<>();
	private final int most;
	private final long maxAgeMillis;

	public Requests(int most, long maxAgeMillis) {
		this.most = most;
		this.maxAgeMillis = maxAgeMillis;
	}

	public void add(long place, T value, long now) {
		if (map.size() >= most && !map.containsKey(place)) makeRoom(now);
		map.put(place, new Entry<>(value, now));
	}

	private synchronized void makeRoom(long now) {
		map.values().removeIf(e -> now - e.at > maxAgeMillis);
		if (map.size() < most) return;
		Long oldest = null;
		long at = Long.MAX_VALUE;
		for (Map.Entry<Long, Entry<T>> e : map.entrySet()) {
			if (e.getValue().at < at) {
				at = e.getValue().at;
				oldest = e.getKey();
			}
		}
		if (oldest != null) map.remove(oldest);
	}

	public T take(long place) {
		Entry<T> e = map.remove(place);
		return e == null ? null : e.value;
	}

	public int size() {
		return map.size();
	}
}
