package com.afterburner.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.BitSet;
import java.util.function.Function;

public final class OreSections {
	public static final boolean CHECK = AllocCheck.CHECK;
	private static final ThreadLocal<OreSections> OF_THREAD = ThreadLocal.withInitial(OreSections::new);

	public static OreSections open(LevelAccessor level, int testedBits, int blobs) {
		OreSections own = OF_THREAD.get();
		OreSections sections = own.inUse ? new OreSections() : own;
		sections.begin(level, testedBits, blobs);
		return sections;
	}

	private LevelAccessor level;
	private boolean inUse;
	private int indexOffset, sectionCount;
	private long[] keys = new long[16];
	private LevelChunkSection[] held = new LevelChunkSection[16];
	private int count;
	private @Nullable LevelChunkSection lastSection;
	private long lastKey;
	private final BitSet bits = new BitSet();
	private double[] data = new double[64 * 4];
	public final Function<BlockPos, BlockState> getter = this::getBlockState;
	private @Nullable BitSet checkBits;

	private OreSections() {
	}

	private void begin(LevelAccessor level, int testedBits, int blobs) {
		inUse = true;
		this.level = level;
		indexOffset = level.getSectionIndexFromSectionY(0);
		sectionCount = level.getSectionsCount();
		count = 0;
		lastSection = null;
		bits.clear();
		if (data.length < blobs * 4) data = new double[blobs * 4];
		if (CHECK) {
			checkBits = new BitSet(testedBits);
			AllocCheck.count(AllocCheck.VEINS);
		}
	}

	public double[] data() {
		return data;
	}

	public boolean testAndSet(int index) {
		boolean was = bits.get(index);
		if (!was) bits.set(index);
		if (CHECK) {
			boolean plain = checkBits.get(index);
			if (!plain) checkBits.set(index);
			AllocCheck.note(AllocCheck.ORE, plain == was, "tested bit " + index);
		}
		return was;
	}

	public @Nullable LevelChunkSection getSection(BlockPos pos) {
		int sectionIndex = SectionPos.blockToSectionCoord(pos.getY()) + indexOffset;
		LevelChunkSection result;
		if (sectionIndex >= 0 && sectionIndex < sectionCount) {
			long key = SectionPos.asLong(pos);
			if (lastSection == null || lastKey != key) {
				LevelChunkSection found = null;
				for (int i = 0; i < count; i++) {
					if (keys[i] == key) {
						found = held[i];
						break;
					}
				}
				if (found == null) {
					ChunkAccess chunk = level.getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
					found = chunk.getSection(sectionIndex);
					found.acquire();
					if (count == keys.length) {
						keys = Arrays.copyOf(keys, count * 2);
						held = Arrays.copyOf(held, count * 2);
					}
					keys[count] = key;
					held[count++] = found;
				}
				lastSection = found;
				lastKey = key;
			}
			result = lastSection;
		} else {
			result = null;
		}
		if (CHECK) {
			LevelChunkSection plain = null;
			int index = level.getSectionIndex(pos.getY());
			if (index >= 0 && index < level.getSectionsCount()) {
				plain = level.getChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ())).getSection(index);
			}
			AllocCheck.note(AllocCheck.ORE, plain == result, "section at " + pos);
		}
		return result;
	}

	public BlockState getBlockState(BlockPos pos) {
		LevelChunkSection section = getSection(pos);
		if (section == null) return Blocks.AIR.defaultBlockState();
		return section.getBlockState(SectionPos.sectionRelative(pos.getX()), SectionPos.sectionRelative(pos.getY()), SectionPos.sectionRelative(pos.getZ()));
	}

	public void close() {
		for (int i = 0; i < count; i++) {
			held[i].release();
			held[i] = null;
		}
		count = 0;
		lastSection = null;
		level = null;
		checkBits = null;
		inUse = false;
	}
}
