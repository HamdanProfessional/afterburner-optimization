package com.afterburner.labs.lod;

import com.afterburner.labs.worldgen.FarLand;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

final class LodWorld {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	static final int MAX_LEVEL = 4;
	private static final int REGION = 32, MAGIC = 0x41424C44, FORMAT = 2;
	private static final long HEAP = Runtime.getRuntime().maxMemory();
	private static final long CACHE_BYTES = Math.clamp(HEAP / 128, 8L << 20, 24L << 20);
	private static final long REGION_BYTES = Math.clamp(HEAP / 32, 16L << 20, 64L << 20);

	final Path folder;
	final int minY, height;
	final boolean skyLight;
	final long identity;
	volatile boolean discard;
	private final Registry<Biome> biomeRegistry;

	private final List<BlockState> states = new ArrayList<>();
	private final Reference2IntOpenHashMap<BlockState> stateIds = new Reference2IntOpenHashMap<>();
	private byte[] kinds = new byte[64], materials = new byte[64];
	private final @Nullable BlockState[] recentStates = new BlockState[256];
	private final int[] recentCells = new int[256];
	private int savedStates;
	private final List<Identifier> biomeNames = new ArrayList<>();
	private final Object2IntOpenHashMap<Identifier> biomeIds = new Object2IntOpenHashMap<>();
	private @Nullable Biome[] biomes = new Biome[16];
	private int savedBiomes;
	private boolean palettesRead;

	private final Long2ObjectOpenHashMap<Region> regions = new Long2ObjectOpenHashMap<>();
	private final LinkedHashMap<Long, LodSheet> cache = new LinkedHashMap<>(256, 0.75F, true);
	private long cacheBytes;
	private long regionBytes;
	final ConcurrentHashMap<Long, Integer> versions = new ConcurrentHashMap<>();
	volatile @Nullable LodGenerator generator;
	volatile boolean closed;
	volatile int epoch;

	LodWorld(Path folder, long identity, int minY, int height, boolean skyLight, Registry<Biome> biomeRegistry) {
		this.folder = folder;
		this.identity = identity;
		this.minY = minY;
		this.height = height;
		this.skyLight = skyLight;
		this.biomeRegistry = biomeRegistry;
		states.add(Blocks.AIR.defaultBlockState());
		states.add(Blocks.STONE.defaultBlockState());
		stateIds.defaultReturnValue(-1);
		biomeIds.defaultReturnValue(-1);
	}

	static long key(int level, int x, int z) {
		return (long) level << 58 | (x & 0x1FFFFFFFL) << 29 | (z & 0x1FFFFFFFL);
	}

	int heightAt(int level) {
		return (height + (1 << level) - 1) >> level;
	}

	private void ensurePalettes() {
		if (palettesRead) return;
		palettesRead = true;
		checkIdentity();
		readPalettes();
	}

	private void checkIdentity() {
		if (discard) return;
		Path file = folder.resolve("world-id.txt");
		String id = Long.toHexString(identity);
		try {
			if (Files.exists(file) && !Files.readString(file, StandardCharsets.UTF_8).strip().equals(id)) {
				LOGGER.info("[Afterburner] Far terrain in {} was saved for another world with this name; starting it again", folder);
				try (var paths = Files.walk(folder)) {
					for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) if (!p.equals(folder)) Files.delete(p);
				}
			}
			if (!Files.exists(file)) {
				Files.createDirectories(folder);
				writeAtomically(file, id.getBytes(StandardCharsets.UTF_8));
			}
		} catch (IOException e) {
			LOGGER.warn("[Afterburner] Couldn't check the far terrain's world in {}: {}", folder, e.toString());
		}
	}

	int stateId(BlockState state) {
		ensurePalettes();
		int id = stateIds.getInt(state);
		if (id < 0) {
			id = states.size();
			states.add(state);
			stateIds.put(state, id);
		}
		return id;
	}

	int cell(BlockState state) {
		ensurePalettes();
		int h = System.identityHashCode(state) & 255;
		if (recentStates[h] != state) {
			byte kind = LodKinds.of(state);
			recentCells[h] = kind == LodKinds.EMPTY ? 0 : stateId(state) << 8 | kind;
			recentStates[h] = state;
		}
		return recentCells[h];
	}

	BlockState state(int id) {
		ensurePalettes();
		return id < states.size() ? states.get(id) : states.get(LodSheet.HIDDEN);
	}

	byte kind(int id) {
		ensurePalettes();
		if (id == LodSheet.AIR) return LodKinds.EMPTY;
		if (id == LodSheet.HIDDEN || id >= states.size()) return LodKinds.SOLID;
		if (id >= kinds.length) kinds = Arrays.copyOf(kinds, Math.max(id + 1, kinds.length * 2));
		byte k = kinds[id];
		if (k == 0) kinds[id] = k = (byte) (LodKinds.of(states.get(id)) + 1);
		return (byte) (k - 1);
	}

	int material(int id) {
		ensurePalettes();
		if (id == LodSheet.AIR || id == LodSheet.HIDDEN || id >= states.size()) return LodKinds.UNKNOWN_SLOT;
		if (id >= materials.length) materials = Arrays.copyOf(materials, Math.max(id + 1, materials.length * 2));
		byte m = materials[id];
		if (m == 0) materials[id] = m = (byte) (LodKinds.material(states.get(id), kind(id)) + 1);
		return m - 1;
	}

	int biomeId(Identifier name) {
		ensurePalettes();
		int id = biomeIds.getInt(name);
		if (id < 0) {
			id = biomeNames.size();
			biomeNames.add(name);
			biomeIds.put(name, id);
		}
		return id;
	}

	@Nullable Biome biome(int id) {
		ensurePalettes();
		id &= LodSheet.BIOME;
		if (id >= biomeNames.size()) return null;
		if (id >= biomes.length) biomes = Arrays.copyOf(biomes, Math.max(id + 1, biomes.length * 2));
		Biome b = biomes[id];
		if (b == null) {
			b = biomeRegistry.getValue(biomeNames.get(id));
			if (b == null) b = biomeRegistry.getValue(Identifier.withDefaultNamespace("plains"));
			biomes[id] = b;
		}
		return b;
	}

	private void readPalettes() {
		try {
			Path file = folder.resolve("palette.txt");
			if (Files.exists(file)) {
				List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
				for (int i = 2; i < lines.size(); i++) {
					BlockState state;
					try {
						state = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, lines.get(i), false).blockState();
					} catch (CommandSyntaxException e) {
						state = Blocks.STONE.defaultBlockState();
					}
					states.add(state);
					stateIds.putIfAbsent(state, states.size() - 1);
				}
			}
			savedStates = states.size();
			Path biomeFile = folder.resolve("biomes.txt");
			if (Files.exists(biomeFile)) {
				for (String line : Files.readAllLines(biomeFile, StandardCharsets.UTF_8)) {
					Identifier name = Identifier.tryParse(line.strip());
					if (name == null) name = Identifier.withDefaultNamespace("plains");
					biomeNames.add(name);
					biomeIds.putIfAbsent(name, biomeNames.size() - 1);
				}
			}
			savedBiomes = biomeNames.size();
		} catch (IOException e) {
			LOGGER.warn("[Afterburner] Couldn't read the far terrain palettes in {}: {}", folder, e.toString());
		}
	}

	@Nullable LodSheet get(int level, int sx, int sz) {
		ensurePalettes();
		long k = key(level, sx, sz);
		LodSheet sheet = cache.get(k);
		if (sheet != null) {
			Region hit = regions.get(key(level, sx >> 5, sz >> 5));
			if (hit != null) hit.lastUse = System.nanoTime();
			return sheet;
		}
		Region region = region(level, sx >> 5, sz >> 5);
		region.lastUse = System.nanoTime();
		int index = (sz & 31) << 5 | (sx & 31);
		byte[] bytes = region.sheets[index];
		if (bytes == null) return null;
		sheet = LodSheet.decode(bytes);
		if (sheet == null) {
			setBytes(region, index, null);
			return null;
		}
		if (sheet.lightMissing()) {
			setBytes(region, index, null);
			region.dirty = true;
			return null;
		}
		if (sheet.dropMadeBefore(FarLand.VERSION)) {
			if (sheet.isEmpty()) {
				setBytes(region, index, null);
				region.dirty = true;
				return null;
			}
			setBytes(region, index, sheet.encode());
			region.dirty = true;
		}
		cachePut(k, sheet);
		return sheet;
	}

	boolean put(int level, int sx, int sz, LodSheet sheet) {
		ensurePalettes();
		long k = key(level, sx, sz);
		Region region = region(level, sx >> 5, sz >> 5);
		region.lastUse = System.nanoTime();
		int index = (sz & 31) << 5 | (sx & 31);
		LodSheet before = cache.get(k);
		if (before != null && region.sheets[index] != null && same(before, sheet)) {
			cachePut(k, sheet);
			return false;
		}
		byte[] bytes = sheet.encode();
		cachePut(k, sheet);
		if (Arrays.equals(region.sheets[index], bytes)) return false;
		setBytes(region, index, bytes);
		region.dirty = true;
		bump(level, sx >> 3, sz >> 3);
		if ((sx & 7) == 0) bump(level, (sx >> 3) - 1, sz >> 3);
		if ((sx & 7) == 7) bump(level, (sx >> 3) + 1, sz >> 3);
		if ((sz & 7) == 0) bump(level, sx >> 3, (sz >> 3) - 1);
		if ((sz & 7) == 7) bump(level, sx >> 3, (sz >> 3) + 1);
		return true;
	}

	private static boolean same(LodSheet a, LodSheet b) {
		return Arrays.equals(a.biomes, b.biomes) && Arrays.deepEquals(a.columns, b.columns);
	}

	private void cachePut(long k, LodSheet sheet) {
		LodSheet old = cache.put(k, sheet);
		cacheBytes += bytesOf(sheet) - (old == null ? 0 : bytesOf(old));
		while (cacheBytes > CACHE_BYTES && cache.size() > 1) {
			Iterator<LodSheet> eldest = cache.values().iterator();
			cacheBytes -= bytesOf(eldest.next());
			eldest.remove();
		}
	}

	static long bytesOf(LodSheet sheet) {
		long n = 2 * 1040L + 64;
		for (long[] runs : sheet.columns) if (runs != null) n += 16 + 8L * runs.length;
		return n;
	}

	private void setBytes(Region region, int index, byte[] bytes) {
		byte[] old = region.sheets[index];
		long delta = (bytes == null ? 0 : bytes.length) - (old == null ? 0 : old.length);
		region.sheets[index] = bytes;
		region.bytes += delta;
		regionBytes += delta;
	}

	private void bump(int level, int nx, int nz) {
		versions.merge(key(level, nx, nz), 1, Integer::sum);
	}

	int version(int level, int nx, int nz) {
		return versions.getOrDefault(key(level, nx, nz), 0) + epoch;
	}

	private Region region(int level, int rx, int rz) {
		long k = key(level, rx, rz);
		Region region = regions.get(k);
		if (region == null) {
			region = new Region(level, rx, rz);
			read(region);
			regions.put(k, region);
		}
		return region;
	}

	private Path file(Region r) {
		return folder.resolve("L" + r.level).resolve("r." + r.rx + "." + r.rz + ".lod");
	}

	private void read(Region region) {
		Path file = file(region);
		if (!Files.exists(file)) return;
		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(Files.readAllBytes(file)))) {
			if (in.readInt() != MAGIC || in.readInt() != FORMAT) return;
			while (true) {
				int index = in.readShort();
				if (index < 0 || index >= REGION * REGION) break;
				int length = in.readInt();
				if (length < 0 || length > 1 << 24) break;
				byte[] bytes = new byte[length];
				in.readFully(bytes);
				setBytes(region, index, bytes);
			}
		} catch (IOException | NegativeArraySizeException e) {
			LOGGER.warn("[Afterburner] Damaged far terrain file {}: {}", file, e.toString());
		}
	}

	void save() {
		if (discard) return;
		ensurePalettes();
		try {
			Files.createDirectories(folder);
			if (states.size() > savedStates || !Files.exists(folder.resolve("palette.txt"))) {
				List<String> lines = new ArrayList<>(states.size());
				lines.add("afterburner:air");
				lines.add("afterburner:hidden");
				for (int i = 2; i < states.size(); i++) lines.add(BlockStateParser.serialize(states.get(i)));
				writeAtomically(folder.resolve("palette.txt"), String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
				savedStates = states.size();
			}
			if (biomeNames.size() > savedBiomes) {
				List<String> lines = new ArrayList<>(biomeNames.size());
				for (Identifier name : biomeNames) lines.add(name.toString());
				writeAtomically(folder.resolve("biomes.txt"), String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
				savedBiomes = biomeNames.size();
			}
			for (Region region : regions.values()) {
				if (!region.dirty) continue;
				int size = 2 * 4 + 2;
				for (byte[] sheet : region.sheets) if (sheet != null) size += 2 + 4 + sheet.length;
				ByteBuffer out = ByteBuffer.allocate(size);
				out.putInt(MAGIC).putInt(FORMAT);
				for (int i = 0; i < region.sheets.length; i++) {
					byte[] sheet = region.sheets[i];
					if (sheet == null) continue;
					out.putShort((short) i).putInt(sheet.length).put(sheet);
				}
				out.putShort((short) -1);
				Path file = file(region);
				Files.createDirectories(file.getParent());
				writeAtomically(file, out.array());
				region.dirty = false;
			}
		} catch (IOException e) {
			LOGGER.warn("[Afterburner] Couldn't save the far terrain in {}: {}", folder, e.toString());
		}
	}

	private static void writeAtomically(Path file, byte[] data) throws IOException {
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.write(tmp, data);
		try {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	void trim() {
		long now = System.nanoTime();
		for (Iterator<Region> it = regions.values().iterator(); it.hasNext(); ) {
			Region region = it.next();
			if (!region.dirty && now - region.lastUse > 60_000_000_000L) {
				regionBytes -= region.bytes;
				it.remove();
			}
		}
		if (regionBytes <= REGION_BYTES) return;
		List<Region> clean = new ArrayList<>();
		for (Region region : regions.values()) if (!region.dirty) clean.add(region);
		clean.sort(Comparator.comparingLong((Region r) -> r.lastUse));
		for (Region region : clean) {
			if (regionBytes <= REGION_BYTES) break;
			regionBytes -= region.bytes;
			regions.remove(key(region.level, region.rx, region.rz));
		}
	}

	private static final class Region {
		final int level, rx, rz;
		final byte[][] sheets = new byte[REGION * REGION][];
		long bytes;
		boolean dirty;
		long lastUse = System.nanoTime();

		Region(int level, int rx, int rz) {
			this.level = level;
			this.rx = rx;
			this.rz = rz;
		}
	}
}
