package com.afterburner.client.render;

import net.minecraft.core.SectionPos;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.chunk.DataLayer;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

public final class LightRefs {
	public interface Source {
		boolean hasBlock();

		boolean hasSky();

		@Nullable DataLayer block(long sectionNode);

		@Nullable DataLayer sky(long sectionNode);

		int skyTop(long zeroNode);

		int skyLowestY();

		boolean stillVisible();
	}

	private static final byte UNSET = 0, ABOVE = 1, OWN = 2, FLAT = 3;

	private @Nullable Source source;
	private int baseX, baseY, baseZ;
	private final DataLayer[] block = new DataLayer[27], sky = new DataLayer[27];
	private final boolean[] blockSet = new boolean[27];
	private final byte[] skyKind = new byte[27];

	public void begin(Source source, int sectionX, int sectionY, int sectionZ) {
		this.source = source;
		baseX = sectionX - 1;
		baseY = sectionY - 1;
		baseZ = sectionZ - 1;
		Arrays.fill(block, null);
		Arrays.fill(sky, null);
		Arrays.fill(blockSet, false);
		Arrays.fill(skyKind, UNSET);
	}

	public void end() {
		source = null;
		Arrays.fill(block, null);
		Arrays.fill(sky, null);
	}

	public @Nullable Source source() {
		return source;
	}

	public int read(int x, int y, int z) {
		int cx = (x >> 4) - baseX, cy = (y >> 4) - baseY, cz = (z >> 4) - baseZ;
		if ((cx | cy | cz) < 0 || cx > 2 || cy > 2 || cz > 2) return -1;
		int cell = (cy * 3 + cz) * 3 + cx;
		Source s = source;
		int blockLight = 0, skyLight = 0;
		if (s.hasBlock()) {
			if (!blockSet[cell]) {
				block[cell] = s.block(SectionPos.asLong(baseX + cx, baseY + cy, baseZ + cz));
				blockSet[cell] = true;
			}
			DataLayer layer = block[cell];
			if (layer != null) blockLight = layer.get(x & 15, y & 15, z & 15);
		}
		if (s.hasSky()) {
			byte kind = skyKind[cell];
			if (kind == UNSET) kind = resolveSky(s, cell, baseX + cx, baseY + cy, baseZ + cz);
			skyLight = switch (kind) {
				case ABOVE -> 15;
				case OWN -> sky[cell].get(x & 15, y & 15, z & 15);
				case FLAT -> sky[cell].get(x & 15, 0, z & 15);
				default -> 0;
			};
		}
		return LightTexture.pack(blockLight, skyLight);
	}

	private byte resolveSky(Source s, int cell, int sx, int sy, int sz) {
		long node = SectionPos.asLong(sx, sy, sz);
		int top = s.skyTop(SectionPos.getZeroNode(node));
		byte kind;
		if (top != s.skyLowestY() && sy < top) {
			DataLayer layer = s.sky(node);
			if (layer != null) {
				sky[cell] = layer;
				kind = OWN;
			} else {
				kind = ABOVE;
				int y = sy;
				while (true) {
					if (++y >= top) break;
					layer = s.sky(SectionPos.asLong(sx, y, sz));
					if (layer != null) {
						sky[cell] = layer;
						kind = FLAT;
						break;
					}
				}
			}
		} else {
			kind = ABOVE;
		}
		skyKind[cell] = kind;
		return kind;
	}
}
