package com.afterburner.world;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class SectionKinds {
	private static final Logger LOGGER = LogManager.getLogger("Afterburner");

	public static final int FLUID = 1, BURN = 2, PATH = 4, FARM = 8, DOOR = 16, SEAT = 32;

	private static final ClassValue<Integer> HOOKS = new ClassValue<Integer>() {
		@Override
		protected Integer computeValue(Class<?> type) {
			int kinds = 0;
			if (declared(type, "isEntityInsideMaterial") || declared(type, "isAABBInsideMaterial") || declared(type, "isAABBInsideLiquid")) kinds |= FLUID;
			if (declared(type, "isBurning")) kinds |= BURN | PATH;
			if (declared(type, "getAiPathNodeType")) kinds |= PATH;
			return kinds;
		}
	};

	private static volatile int ready;
	private static final java.util.concurrent.atomic.AtomicLongArray CHECKED = new java.util.concurrent.atomic.AtomicLongArray(6);

	private SectionKinds() {
	}

	public static final java.util.concurrent.atomic.AtomicLong CLOCK = new java.util.concurrent.atomic.AtomicLong();

	public static int kindsOf(IBlockState state) {
		return state instanceof StateKinds ? ((StateKinds) state).ab$kinds() : compute(state);
	}

	public static int compute(IBlockState state) {
		Block block = state.getBlock();
		int kinds = HOOKS.get(block.getClass());
		if (state.getMaterial().isLiquid()) kinds |= FLUID;
		if (block == Blocks.FIRE || block == Blocks.LAVA || block == Blocks.FLOWING_LAVA) kinds |= BURN;
		if (block == Blocks.CACTUS || block == Blocks.FIRE) kinds |= PATH;
		if (block == Blocks.FARMLAND) kinds |= FARM;
		if (block == Blocks.CHEST || block == Blocks.LIT_FURNACE || block == Blocks.BED) kinds |= SEAT;
		if (block instanceof net.minecraft.block.BlockDoor && state.getMaterial() == net.minecraft.block.material.Material.WOOD) kinds |= DOOR;
		return kinds;
	}

	public static int count(ExtendedBlockStorage section, int kind) {
		return ((KindCounts) section).ab$count(kind);
	}

	public static boolean noneIn(World world, int x0, int y0, int z0, int x1, int y1, int z1, int kind) {
		if (x1 < x0 || y1 < y0 || z1 < z0) return true;
		if (y1 < 0 || y0 > 255) return true;
		if (!ready() || world.getWorldType() == net.minecraft.world.WorldType.DEBUG_ALL_BLOCK_STATES) return false;
		int sy0 = MathHelper.clamp(y0 >> 4, 0, 15), sy1 = MathHelper.clamp(y1 >> 4, 0, 15);
		for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
			for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
				Chunk chunk = world.getChunkProvider().getLoadedChunk(cx, cz);
				if (chunk == null) return false;
				ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
				for (int sy = sy0; sy <= sy1; sy++) {
					ExtendedBlockStorage section = sections[sy];
					if (section != Chunk.NULL_BLOCK_STORAGE && count(section, kind) != 0) return false;
				}
			}
		}
		return true;
	}

	public static boolean noneInBox(World world, net.minecraft.util.math.AxisAlignedBB box, int kind) {
		if (!com.afterburner.entity.SectionCounts.plainWorld(world)) return false;
		int x0 = MathHelper.floor(box.minX), x1 = MathHelper.ceil(box.maxX) - 1;
		int y0 = MathHelper.floor(box.minY), y1 = MathHelper.ceil(box.maxY) - 1;
		int z0 = MathHelper.floor(box.minZ), z1 = MathHelper.ceil(box.maxZ) - 1;
		return noneChecked(world, x0, y0, z0, x1, y1, z1, kind);
	}

	public static boolean noneChecked(World world, int x0, int y0, int z0, int x1, int y1, int z1, int kind) {
		if (!noneIn(world, x0, y0, z0, x1, y1, z1, kind)) return false;
		if (com.afterburner.Checks.SECTION_KINDS.on) {
			CHECKED.incrementAndGet(Integer.numberOfTrailingZeros(kind) % 6);
			boolean any = anyIn(world, x0, y0, z0, x1, y1, z1, kind);
			com.afterburner.Checks.SECTION_KINDS.count(!any, "kind " + kind + " found in " + x0 + "," + y0 + "," + z0 + " to " + x1 + "," + y1 + "," + z1 + " where the sections count none");
			return !any;
		}
		return true;
	}

	public static String checkedSummary() {
		return "fluid " + CHECKED.get(0) + ", burn " + CHECKED.get(1) + ", path " + CHECKED.get(2) + ", farm " + CHECKED.get(3)
				+ ", door " + CHECKED.get(4) + ", seat " + CHECKED.get(5);
	}

	public static boolean anyIn(World world, int x0, int y0, int z0, int x1, int y1, int z1, int kind) {
		net.minecraft.util.math.BlockPos.MutableBlockPos pos = new net.minecraft.util.math.BlockPos.MutableBlockPos();
		for (int x = x0; x <= x1; x++) {
			for (int y = y0; y <= y1; y++) {
				for (int z = z0; z <= z1; z++) {
					if ((kindsOf(world.getBlockState(pos.setPos(x, y, z))) & kind) != 0) return true;
				}
			}
		}
		return false;
	}

	public static boolean ready() {
		int state = ready;
		if (state == 0) {
			synchronized (SectionKinds.class) {
				state = ready;
				if (state == 0) {
					state = selfTest() ? 1 : -1;
					ready = state;
				}
			}
		}
		return state > 0;
	}

	private static boolean selfTest() {
		try {
			ExtendedBlockStorage section = new ExtendedBlockStorage(0, true);
			boolean ok = count(section, FLUID) == 0;
			section.set(1, 2, 3, Blocks.WATER.getDefaultState());
			ok &= count(section, FLUID) == 1;
			section.set(1, 2, 3, Blocks.FIRE.getDefaultState());
			ok &= count(section, FLUID) == 0 && count(section, BURN) == 1 && count(section, PATH) == 1;
			section.set(1, 2, 3, Blocks.OAK_DOOR.getDefaultState());
			ok &= count(section, BURN) == 0 && count(section, PATH) == 0 && count(section, DOOR) == 1;
			section.set(1, 2, 3, Blocks.FARMLAND.getDefaultState());
			ok &= count(section, DOOR) == 0 && count(section, FARM) == 1;
			section.set(1, 2, 3, Blocks.CHEST.getDefaultState());
			ok &= count(section, FARM) == 0 && count(section, SEAT) == 1;
			section.set(1, 2, 3, Blocks.AIR.getDefaultState());
			ok &= count(section, SEAT) == 0;
			if (!ok) LOGGER.warn("Afterburner: block counts per section didn't keep up in the start check (another mod changes the same code); the fluid, fire and path skips stay off");
			return ok;
		} catch (RuntimeException | LinkageError e) {
			LOGGER.warn("Afterburner: block counts per section failed their start check; the fluid, fire and path skips stay off", e);
			return false;
		}
	}

	private static boolean declared(Class<?> type, String name) {
		for (Class<?> c = type; c != null && c != Block.class; c = c.getSuperclass()) {
			try {
				for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
					if (m.getName().equals(name)) return true;
				}
			} catch (LinkageError e) {
				return true;
			}
		}
		return false;
	}
}
