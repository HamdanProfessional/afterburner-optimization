package com.afterburner.client.render;

import com.afterburner.Features;
import com.mojang.blaze3d.vertex.StagingBuffer;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;

public final class UploadBudget {
	private static final long TARGET_NS = Long.getLong("afterburner.uploadBudgetMicros", 2000) * 1000;
	private static final long BACKLOG_NS = Long.getLong("afterburner.uploadBacklogMicros", 5000) * 1000;
	private static final long MIN_BYTES = 512 * 1024;
	private static final int MAX_WAIT = 20;
	private static final long LEARN_BYTES = 256 * 1024;

	public static boolean inFrame;

	private static final Reference2LongOpenHashMap<Object> ORIGINS = new Reference2LongOpenHashMap<>();
	private static Reference2IntOpenHashMap<Object> waited = new Reference2IntOpenHashMap<>();
	private static double rate;
	private static boolean backlog;

	public static long framesHeld, meshesHeld, maxHeld, uploadNanos, maxUploadNanos, frames;

	private UploadBudget() {
	}

	public static void staged(Object mesh, BlockPos origin) {
		synchronized (ORIGINS) {
			if (ORIGINS.size() > 50_000) ORIGINS.clear();
			ORIGINS.put(mesh, origin.asLong());
		}
	}

	public interface Staged {
		Object2ObjectOpenHashMap<Object, Object> afterburner$staged();

		ObjectOpenHashSet<Object> afterburner$skipped();
	}

	public static void run(List<UberGpuBuffer<?>> buffers, StagingBuffer staging, double stagingFill, Vec3 camera,
			ToLongFunction<Object> size, Runnable upload) {
		long start = System.nanoTime();
		if (!inFrame || !Features.UPLOAD_BUDGET.enabled() || rate == 0 || stagingFill > 0.5) {
			long bytes = total(buffers, size);
			upload.run();
			learn(bytes, System.nanoTime() - start);
			forgetUploaded(buffers, null);
			return;
		}
		Reference2LongOpenHashMap<Object> bytes = new Reference2LongOpenHashMap<>();
		long all = 0;
		for (UberGpuBuffer<?> b : buffers) {
			Staged s = (Staged) b;
			for (var e : s.afterburner$staged().entrySet()) {
				if (s.afterburner$skipped().contains(e.getKey())) continue;
				long n = size.applyAsLong(e.getValue());
				bytes.addTo(e.getKey(), n);
				all += n;
			}
		}
		long budget = Math.max(MIN_BYTES, (long) (rate * (backlog ? BACKLOG_NS : TARGET_NS)));
		if (all <= budget) {
			backlog = false;
			upload.run();
			learn(all, System.nanoTime() - start);
			forgetUploaded(buffers, null);
			waited.clear();
			return;
		}
		List<Object> meshes = new ArrayList<>(bytes.keySet());
		double[] order = new double[meshes.size()];
		Reference2IntOpenHashMap<Object> index = new Reference2IntOpenHashMap<>();
		synchronized (ORIGINS) {
			for (int i = 0; i < meshes.size(); i++) {
				Object m = meshes.get(i);
				index.put(m, i);
				if (waited.getInt(m) >= MAX_WAIT) {
					order[i] = -1;
					continue;
				}
				if (!ORIGINS.containsKey(m)) continue;
				long p = ORIGINS.getLong(m);
				double dx = BlockPos.getX(p) + 8 - camera.x, dy = BlockPos.getY(p) + 8 - camera.y, dz = BlockPos.getZ(p) + 8 - camera.z;
				order[i] = dx * dx + dy * dy + dz * dz;
			}
		}
		meshes.sort((a, b) -> Double.compare(order[index.getInt(a)], order[index.getInt(b)]));
		ObjectOpenHashSet<Object> held = new ObjectOpenHashSet<>();
		long taken = 0;
		for (Object m : meshes) {
			long n = bytes.getLong(m);
			if (taken == 0 || taken + n <= budget || waited.getInt(m) >= MAX_WAIT) taken += n;
			else held.add(m);
		}
		List<Object[]> out = new ArrayList<>();
		for (UberGpuBuffer<?> b : buffers) {
			Staged s = (Staged) b;
			var map = s.afterburner$staged();
			for (var it = map.entrySet().iterator(); it.hasNext(); ) {
				var e = it.next();
				if (held.contains(e.getKey())) {
					out.add(new Object[] {map, e.getKey(), e.getValue()});
					it.remove();
				}
			}
		}
		try {
			upload.run();
		} finally {
			for (Object[] o : out) {
				@SuppressWarnings("unchecked") var map = (Object2ObjectOpenHashMap<Object, Object>) o[0];
				map.put(o[1], o[2]);
			}
		}
		learn(taken, System.nanoTime() - start);
		Reference2IntOpenHashMap<Object> next = new Reference2IntOpenHashMap<>();
		for (Object m : held) next.put(m, waited.getInt(m) + 1);
		waited = next;
		forgetUploaded(buffers, held);
		backlog = true;
		framesHeld++;
		meshesHeld += held.size();
		maxHeld = Math.max(maxHeld, held.size());
	}

	private static long total(List<UberGpuBuffer<?>> buffers, ToLongFunction<Object> size) {
		long all = 0;
		for (UberGpuBuffer<?> b : buffers) for (Object v : ((Staged) b).afterburner$staged().values()) all += size.applyAsLong(v);
		return all;
	}

	private static void learn(long bytes, long nanos) {
		frames++;
		uploadNanos += nanos;
		maxUploadNanos = Math.max(maxUploadNanos, nanos);
		if (bytes < LEARN_BYTES || nanos <= 0) return;
		double r = (double) bytes / nanos;
		rate = rate == 0 ? r : rate * 0.8 + r * 0.2;
	}

	private static void forgetUploaded(List<UberGpuBuffer<?>> buffers, ObjectOpenHashSet<Object> held) {
		synchronized (ORIGINS) {
			if (ORIGINS.isEmpty()) return;
			ObjectOpenHashSet<Object> still = new ObjectOpenHashSet<>();
			for (UberGpuBuffer<?> b : buffers) still.addAll(((Staged) b).afterburner$staged().keySet());
			if (held != null) still.addAll(held);
			ORIGINS.keySet().removeIf(k -> !still.contains(k));
		}
	}

	public static void resetStats() {
		framesHeld = meshesHeld = maxHeld = uploadNanos = maxUploadNanos = frames = 0;
	}
}
