package com.afterburner.client.perf;

import java.util.function.IntUnaryOperator;

public final class PrefixPick {
	private PrefixPick() {
	}

	public static int[] build(int n, IntUnaryOperator weight) {
		int[] prefix = new int[n];
		long sum = 0;
		for (int i = 0; i < n; i++) {
			int w = weight.applyAsInt(i);
			if (w < 0) return null;
			sum += w;
			if (sum > Integer.MAX_VALUE) return null;
			prefix[i] = (int) sum;
		}
		return prefix;
	}

	public static int find(int[] prefix, int index) {
		int lo = 0, hi = prefix.length - 1, found = -1;
		while (lo <= hi) {
			int mid = (lo + hi) >>> 1;
			if (prefix[mid] > index) {
				found = mid;
				hi = mid - 1;
			} else {
				lo = mid + 1;
			}
		}
		return found;
	}
}
