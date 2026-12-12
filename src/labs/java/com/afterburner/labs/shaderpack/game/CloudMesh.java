package com.afterburner.labs.shaderpack.game;

import java.nio.ByteBuffer;
import java.util.Arrays;

public final class CloudMesh {
	public enum Level {
		ABOVE_CLOUDS, INSIDE_CLOUDS, BELOW_CLOUDS
	}

	public static final int DOWN = 0, UP = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;
	public static final int FLAG_INSIDE_FACE = 16, FLAG_USE_TOP_COLOR = 32;
	public static final float CELL_X = 12.0F, CELL_Y = 4.0F, CELL_Z = 12.0F;
	public static final int STRIDE = 28;

	private static final float[] SHADE = {0.7F, 1.0F, 0.8F, 0.8F, 0.9F, 0.9F};
	private static final int PACKED_X = 0xF03CC3, PACKED_Y = 0x6666F0, PACKED_Z = 0xC3F066;
	private static final int[][] NORMAL = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

	private int[] data = new int[5 * 256];
	private int count;

	private CloudMesh() {
	}

	public int faces() {
		return this.count;
	}

	public int cellX(int face) {
		return this.data[face * 5];
	}

	public int cellZ(int face) {
		return this.data[face * 5 + 1];
	}

	public int direction(int face) {
		return this.data[face * 5 + 2] & 7;
	}

	public int flags(int face) {
		return this.data[face * 5 + 2] & ~7;
	}

	public int texelX(int face) {
		return this.data[face * 5 + 3];
	}

	public int texelY(int face) {
		return this.data[face * 5 + 4];
	}

	public byte[] encoded() {
		byte[] out = new byte[this.count * 3];
		for (int i = 0; i < this.count; i++) {
			int x = this.cellX(i), z = this.cellZ(i);
			int dirAndFlags = this.data[i * 5 + 2];
			dirAndFlags |= (x & 1) << 7;
			dirAndFlags |= (z & 1) << 6;
			out[i * 3] = (byte) (x >> 1);
			out[i * 3 + 1] = (byte) (z >> 1);
			out[i * 3 + 2] = (byte) dirAndFlags;
		}
		return out;
	}

	private void add(int x, int z, int direction, int flags, int texelX, int texelY) {
		if (this.count * 5 + 5 > this.data.length) this.data = Arrays.copyOf(this.data, this.data.length * 2);
		int i = this.count++ * 5;
		this.data[i] = x;
		this.data[i + 1] = z;
		this.data[i + 2] = direction | flags;
		this.data[i + 3] = texelX;
		this.data[i + 4] = texelY;
	}

	public static CloudMesh build(long[] cells, int width, int height, Level level, int centerX, int centerZ, boolean extrude, int radius) {
		CloudMesh mesh = new CloudMesh();
		for (int ring = 0; ring <= 2 * radius; ring++) {
			for (int relX = -ring; relX <= ring; relX++) {
				int relZ = ring - Math.abs(relX);
				if (relZ >= 0 && relZ <= radius && relX * relX + relZ * relZ <= radius * radius) {
					if (relZ != 0) mesh.cell(cells, width, height, level, centerX, centerZ, extrude, relX, -relZ);
					mesh.cell(cells, width, height, level, centerX, centerZ, extrude, relX, relZ);
				}
			}
		}
		return mesh;
	}

	private void cell(long[] cells, int width, int height, Level level, int centerX, int centerZ, boolean extrude, int x, int z) {
		int texelX = Math.floorMod(centerX + x, width);
		int texelY = Math.floorMod(centerZ + z, height);
		long cell = cells[texelX + texelY * width];
		if (cell == 0L) return;
		if (!extrude) {
			this.add(x, z, DOWN, FLAG_USE_TOP_COLOR, texelX, texelY);
			return;
		}
		if (level != Level.BELOW_CLOUDS) this.add(x, z, UP, 0, texelX, texelY);
		if (level != Level.ABOVE_CLOUDS) this.add(x, z, DOWN, 0, texelX, texelY);
		if ((cell >> 3 & 1L) != 0L && z > 0) this.add(x, z, NORTH, 0, texelX, texelY);
		if ((cell >> 1 & 1L) != 0L && z < 0) this.add(x, z, SOUTH, 0, texelX, texelY);
		if ((cell & 1L) != 0L && x > 0) this.add(x, z, WEST, 0, texelX, texelY);
		if ((cell >> 2 & 1L) != 0L && x < 0) this.add(x, z, EAST, 0, texelX, texelY);
		if (Math.abs(x) <= 1 && Math.abs(z) <= 1) {
			for (int direction = 0; direction < 6; direction++) this.add(x, z, direction, FLAG_INSIDE_FACE, texelX, texelY);
		}
	}

	public static int corner(int direction, int quadVertex, boolean inside) {
		return direction * 4 + (inside ? 3 - quadVertex : quadVertex);
	}

	public static int bit(int axis, int cornerIndex) {
		int packed = axis == 0 ? PACKED_X : axis == 1 ? PACKED_Y : PACKED_Z;
		return (packed >> cornerIndex) & 1;
	}

	public int bytes() {
		return this.count * 4 * STRIDE;
	}

	public void write(ByteBuffer out, int argb, int width, int height) {
		int a = argb >>> 24, r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
		for (int f = 0; f < this.count; f++) {
			int direction = this.direction(f);
			int flags = this.flags(f);
			boolean inside = (flags & FLAG_INSIDE_FACE) != 0;
			float shade = SHADE[(flags & FLAG_USE_TOP_COLOR) != 0 ? UP : direction];
			byte cr = (byte) Math.round(shade * r), cg = (byte) Math.round(shade * g), cb = (byte) Math.round(shade * b);
			float u = (this.texelX(f) + 0.5F) / width, v = (this.texelY(f) + 0.5F) / height;
			int sign = inside ? -127 : 127;
			byte nx = (byte) (NORMAL[direction][0] * sign), ny = (byte) (NORMAL[direction][1] * sign), nz = (byte) (NORMAL[direction][2] * sign);
			for (int q = 0; q < 4; q++) {
				int index = corner(direction, q, inside);
				out.putFloat((this.cellX(f) + bit(0, index)) * CELL_X);
				out.putFloat(bit(1, index) * CELL_Y);
				out.putFloat((this.cellZ(f) + bit(2, index)) * CELL_Z);
				out.putFloat(u).putFloat(v);
				out.put(cr).put(cg).put(cb).put((byte) a);
				out.put(nx).put(ny).put(nz).put((byte) 0);
			}
		}
	}
}
