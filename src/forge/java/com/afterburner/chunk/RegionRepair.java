package com.afterburner.chunk;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.storage.RegionBitmap;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RegionRepair {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final Pattern NAME = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
	private static final int SECTOR = 4096;
	private static final long NBT_LIMIT = 256L * 1024 * 1024;

	private RegionRepair() {
	}

	public record Result(int damaged, int recovered, int ambiguous, boolean backedUp) {
		static final Result NONE = new Result(0, 0, 0, false);
	}

	private record Candidate(int index, int sector, int sectors, long lastUpdate, boolean hasStamp) {
	}

	public interface HeaderWriter {
		void write() throws IOException;
	}

	public static Result repair(Path path, String type, FileChannel file, IntBuffer offsets, IntBuffer timestamps, RegionBitmap used, HeaderWriter writer) {
		try {
			return repair0(path, type, file, offsets, timestamps, used, writer);
		} catch (Throwable t) {
			LOGGER.warn("[Afterburner] Could not check the header of region file {}: {}", path, t.toString());
			return Result.NONE;
		}
	}

	private static Result repair0(Path path, String type, FileChannel file, IntBuffer offsets, IntBuffer timestamps, RegionBitmap used, HeaderWriter writer) throws IOException {
		boolean chunks = "chunk".equals(type);
		if (!chunks && !"entities".equals(type)) return Result.NONE;
		Matcher m = NAME.matcher(path.getFileName().toString());
		if (!m.matches()) return Result.NONE;
		int regionX = Integer.parseInt(m.group(1));
		int regionZ = Integer.parseInt(m.group(2));

		long size = file.size();
		if (size <= 2 * SECTOR) return Result.NONE;
		ByteBuffer raw = ByteBuffer.allocate(SECTOR);
		while (raw.hasRemaining()) {
			if (file.read(raw, raw.position()) < 0) return Result.NONE;
		}
		raw.flip();
		IntBuffer rawOffsets = raw.asIntBuffer();

		BitSet damaged = new BitSet(1024);
		BitSet owned = new BitSet();
		ByteBuffer head = ByteBuffer.allocate(5);
		for (int i = 0; i < 1024; i++) {
			int offset = rawOffsets.get(i);
			if (offset == 0) continue;
			int sector = offset >> 8 & 0xFFFFFF;
			int count = offset & 0xFF;
			if (sector < 2 || count == 0 || sector * 4096L > size) {
				damaged.set(i);
			} else if (plausible(file, sector, count, size, head)) {
				owned.set(sector, sector + count);
			} else {
				damaged.set(i);
			}
		}
		if (damaged.isEmpty()) return Result.NONE;

		List<Candidate> found = new ArrayList<>();
		int totalSectors = (int) ((size + SECTOR - 1) / SECTOR);
		for (int s = 2; s < totalSectors; ) {
			if (owned.get(s)) {
				s++;
				continue;
			}
			Candidate c = probe(file, s, size, owned, regionX, regionZ, chunks, damaged, head);
			s += c != null ? c.sectors() : 1;
			if (c != null) found.add(c);
		}

		Candidate[] best = new Candidate[1024];
		boolean[] tied = new boolean[1024];
		int[] seen = new int[1024];
		for (Candidate c : found) {
			seen[c.index()]++;
			Candidate b = best[c.index()];
			if (b == null) {
				best[c.index()] = c;
			} else if (c.hasStamp() && b.hasStamp() && c.lastUpdate() > b.lastUpdate()) {
				best[c.index()] = c;
				tied[c.index()] = false;
			} else if (!c.hasStamp() || !b.hasStamp() || c.lastUpdate() == b.lastUpdate()) {
				tied[c.index()] = true;
			}
		}
		int recovered = 0;
		int ambiguous = 0;
		List<Candidate> chosen = new ArrayList<>();
		for (int i = damaged.nextSetBit(0); i >= 0; i = damaged.nextSetBit(i + 1)) {
			if (best[i] == null) continue;
			if (tied[i]) {
				ambiguous++;
				LOGGER.warn("[Afterburner] Region file {}: {} copies of chunk entry {} and no way to tell the newest; left empty", path, seen[i], i);
			} else {
				chosen.add(best[i]);
			}
		}
		if (chosen.isEmpty()) {
			LOGGER.warn("[Afterburner] Region file {}: {} damaged header entries, nothing recoverable", path, damaged.cardinality());
			return new Result(damaged.cardinality(), 0, ambiguous, false);
		}

		Path backup = path.resolveSibling(path.getFileName() + ".afterburner-bak");
		if (!Files.exists(backup)) {
			Files.copy(path, backup, StandardCopyOption.COPY_ATTRIBUTES);
		}
		int stamp = (int) (Files.getLastModifiedTime(path).toMillis() / 1000L);
		for (Candidate c : chosen) {
			offsets.put(c.index(), c.sector() << 8 | c.sectors());
			timestamps.put(c.index(), stamp);
			used.force(c.sector(), c.sectors());
			recovered++;
		}
		writer.write();
		LOGGER.warn("[Afterburner] Region file {}: recovered {} of {} damaged header entries from the chunk data in the file ({} left empty as ambiguous); original kept as {}",
				path, recovered, damaged.cardinality(), ambiguous, backup.getFileName());
		return new Result(damaged.cardinality(), recovered, ambiguous, true);
	}

	private static boolean plausible(FileChannel file, int sector, int count, long size, ByteBuffer head) throws IOException {
		head.clear();
		file.read(head, sector * 4096L);
		if (head.position() < 5) return false;
		int length = head.getInt(0);
		byte version = head.get(4);
		if ((version & 128) != 0) return RegionFileVersion.isValidVersion(version & 127);
		if (!RegionFileVersion.isValidVersion(version)) return false;
		return length >= 1 && length - 1 <= count * 4096 - 5;
	}

	private static Candidate probe(FileChannel file, int sector, long size, BitSet owned, int regionX, int regionZ, boolean chunks, BitSet damaged, ByteBuffer head) throws IOException {
		long start = sector * 4096L;
		head.clear();
		file.read(head, start);
		if (head.position() < 5) return null;
		int length = head.getInt(0);
		byte version = head.get(4);
		if ((version & 128) != 0 || length < 2 || !RegionFileVersion.isValidVersion(version) || version == RegionFileVersion.VERSION_CUSTOM.getId()) return null;
		if (start + 4 + length > size) return null;
		int sectors = (length + 4 + SECTOR - 1) / SECTOR;
		if (sectors >= 256) return null;
		for (int s = sector; s < sector + sectors; s++) {
			if (owned.get(s)) return null;
		}
		byte[] data = new byte[length - 1];
		ByteBuffer buf = ByteBuffer.wrap(data);
		long at = start + 5;
		while (buf.hasRemaining()) {
			int n = file.read(buf, at + buf.position());
			if (n < 0) return null;
		}
		CompoundTag tag;
		try (DataInputStream in = new DataInputStream(RegionFileVersion.fromId(version).wrap(new ByteArrayInputStream(data)))) {
			tag = NbtIo.read(in, NbtAccounter.create(NBT_LIMIT));
		} catch (Throwable t) {
			return null;
		}
		int x;
		int z;
		if (chunks) {
			if (!tag.contains("xPos", Tag.TAG_INT) || !tag.contains("zPos", Tag.TAG_INT)) return null;
			x = tag.getInt("xPos");
			z = tag.getInt("zPos");
		} else {
			if (!tag.contains("Position", Tag.TAG_INT_ARRAY)) return null;
			int[] pos = tag.getIntArray("Position");
			if (pos.length != 2) return null;
			x = pos[0];
			z = pos[1];
		}
		if (x >> 5 != regionX || z >> 5 != regionZ) return null;
		int index = (x & 31) + (z & 31) * 32;
		if (!damaged.get(index)) return null;
		boolean stamped = chunks && tag.contains("LastUpdate", Tag.TAG_LONG);
		return new Candidate(index, sector, sectors, stamped ? tag.getLong("LastUpdate") : 0L, stamped);
	}
}
