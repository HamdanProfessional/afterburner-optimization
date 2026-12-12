package com.afterburner.labs.lod;

import java.util.ArrayList;
import org.jspecify.annotations.Nullable;

final class LodShadowPick<N> {
	static final int DETAIL = 256;

	interface Host<N> {
		@Nullable N node(int level, int nx, int nz);

		boolean built(N node);

		boolean drawable(N node);

		int quads(N node);

		int minY(N node);

		int maxY(N node);

		boolean upToDate(N node, int level, int nx, int nz);

		boolean overlapsSquare(int x0, int z0, int size);

		boolean skipped(int level, int x0, int z0, int size, double farthest);

		long stamp(N node);
	}

	static final class Volume {
		final double[] planes = new double[24];
		final double margin;

		Volume(double[] projection, double[] view, double margin) {
			this.margin = margin;
			double[] clip = new double[16];
			for (int col = 0; col < 4; col++) {
				for (int row = 0; row < 4; row++) {
					double sum = 0.0;
					for (int k = 0; k < 4; k++) sum += projection[k * 4 + row] * view[col * 4 + k];
					clip[col * 4 + row] = sum;
				}
			}
			for (int i = 0; i < 6; i++) {
				int row = i >> 1;
				double sign = (i & 1) == 0 ? 1.0 : -1.0;
				double a = clip[3] + sign * clip[row], b = clip[7] + sign * clip[4 + row], c = clip[11] + sign * clip[8 + row];
				double d = clip[15] + sign * clip[12 + row];
				double length = Math.sqrt(a * a + b * b + c * c);
				this.planes[i * 4] = a / length;
				this.planes[i * 4 + 1] = b / length;
				this.planes[i * 4 + 2] = c / length;
				this.planes[i * 4 + 3] = d / length;
			}
		}

		boolean intersects(double x0, double y0, double z0, double x1, double y1, double z1) {
			for (int i = 0; i < 6; i++) {
				double nx = this.planes[i * 4], ny = this.planes[i * 4 + 1], nz = this.planes[i * 4 + 2];
				double value = nx * (nx >= 0.0 ? x1 : x0) + ny * (ny >= 0.0 ? y1 : y0) + nz * (nz >= 0.0 ? z1 : z0) + this.planes[i * 4 + 3];
				if (value + this.margin < 0.0) return false;
			}
			return true;
		}
	}

	static final class Setup {
		double camX, camY, camZ;
		int lodBlocks, unit, maxLevel, minY, height;
		@Nullable Volume volume;
	}

	final ArrayList<N> picked = new ArrayList<>();
	int maxQuads;
	long signature;
	private Host<N> host;
	private Setup setup;

	void pick(Host<N> host, Setup setup) {
		this.host = host;
		this.setup = setup;
		this.picked.clear();
		this.maxQuads = 0;
		this.signature = 0L;
		Volume volume = setup.volume;
		if (volume == null) return;
		int root = setup.unit << setup.maxLevel;
		int fx = (int) Math.floor(setup.camX), fz = (int) Math.floor(setup.camZ);
		int minX = Math.floorDiv(fx - setup.lodBlocks, root), maxX = Math.floorDiv(fx + setup.lodBlocks, root);
		int minZ = Math.floorDiv(fz - setup.lodBlocks, root), maxZ = Math.floorDiv(fz + setup.lodBlocks, root);
		for (int nz = minZ; nz <= maxZ; nz++) {
			for (int nx = minX; nx <= maxX; nx++) this.visit(setup.maxLevel, nx, nz);
		}
		this.host = null;
		this.setup = null;
	}

	private void visit(int level, int nx, int nz) {
		Setup s = this.setup;
		int size = s.unit << level;
		int x0 = nx * size, z0 = nz * size;
		if (distance(s, x0, z0, size) > s.lodBlocks) return;
		N node = this.host.node(level, nx, nz);
		boolean built = node != null && this.host.built(node);
		double minY = s.minY, maxY = s.minY + s.height;
		if (built && this.host.quads(node) > 0) {
			minY = this.host.minY(node);
			maxY = this.host.maxY(node);
		}
		if (!s.volume.intersects(x0 - s.camX, minY - s.camY, z0 - s.camZ, x0 + size - s.camX, maxY - s.camY, z0 + size - s.camZ)) return;
		double distance = distance(s, x0, z0, size);
		boolean coarse = level >= 2 && this.host.overlapsSquare(x0, z0, size);
		boolean split = level > 0 && (distance < (double) (DETAIL << level) || coarse);
		if (!split) {
			this.use(level, nx, nz, x0, z0, size);
			return;
		}
		if (built && this.host.quads(node) == 0 && this.host.upToDate(node, level, nx, nz)) return;
		int half = size >> 1;
		boolean ready = true;
		for (int i = 0; i < 4; i++) {
			int cx = nx * 2 + (i & 1), cz = nz * 2 + (i >> 1);
			if (distance(s, cx * half, cz * half, half) > s.lodBlocks) continue;
			N child = this.host.node(level - 1, cx, cz);
			if (child == null || !this.host.built(child)) {
				ready = false;
				break;
			}
		}
		if (ready || !built || coarse) {
			for (int i = 0; i < 4; i++) this.visit(level - 1, nx * 2 + (i & 1), nz * 2 + (i >> 1));
			return;
		}
		this.use(level, nx, nz, x0, z0, size);
	}

	private void use(int level, int nx, int nz, int x0, int z0, int size) {
		Setup s = this.setup;
		if (level <= 1 && this.host.skipped(level, x0, z0, size, farthest(s, x0, z0, size))) return;
		N node = this.host.node(level, nx, nz);
		if (node == null || !this.host.drawable(node)) return;
		this.picked.add(node);
		this.maxQuads = Math.max(this.maxQuads, this.host.quads(node));
		this.signature += mix(((long) level << 58 | (nx & 0x1FFFFFFFL) << 29 | (nz & 0x1FFFFFFFL)) ^ this.host.stamp(node) * 0x9E3779B97F4A7C15L);
	}

	private static long mix(long z) {
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}

	static double distance(Setup s, int x0, int z0, int size) {
		double dx = Math.max(0, Math.max(x0 - s.camX, s.camX - (x0 + size)));
		double dz = Math.max(0, Math.max(z0 - s.camZ, s.camZ - (z0 + size)));
		return Math.sqrt(dx * dx + dz * dz);
	}

	static double farthest(Setup s, int x0, int z0, int size) {
		double dx = Math.max(Math.abs(x0 - s.camX), Math.abs(x0 + size - s.camX));
		double dz = Math.max(Math.abs(z0 - s.camZ), Math.abs(z0 + size - s.camZ));
		return Math.sqrt(dx * dx + dz * dz);
	}
}
