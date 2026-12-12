package com.afterburner.tick;

import com.afterburner.Afterburner;
import com.afterburner.mixin.entity.CompoundContainerAccessor;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.DropperBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class SleepingHoppers {
	public static final int HEARTBEAT_TRIES = 12;

	public interface Watched {
		@Nullable List<HopperBlockEntity> afterburner$watchers();

		void afterburner$watchers(@Nullable List<HopperBlockEntity> watchers);
	}

	public interface Sleeper {
		boolean afterburner$moving();

		void afterburner$wake();

		void afterburner$saw(boolean above, BlockEntity entity);

		void afterburner$forget();
	}

	private SleepingHoppers() {
	}

	public static void changed(BlockEntity entity) {
		Watched watched = (Watched) entity;
		List<HopperBlockEntity> watchers = watched.afterburner$watchers();
		if (watchers != null) {
			watched.afterburner$watchers(null);
			for (int i = 0; i < watchers.size(); i++) {
				((Sleeper) watchers.get(i)).afterburner$wake();
			}
		}
		if (entity instanceof Sleeper hopper) hopper.afterburner$wake();
	}

	public static void itemsChanged(BlockEntity entity) {
		if (entity instanceof Sleeper hopper && hopper.afterburner$moving()) return;
		changed(entity);
	}

	public static void removed(BlockEntity entity) {
		changed(entity);
		if (entity instanceof Sleeper hopper) hopper.afterburner$forget();
	}

	public static @Nullable Container saw(Hopper hopper, boolean above, @Nullable Container found) {
		if (hopper instanceof Sleeper sleeper && found != null) {
			BlockEntity entity = found instanceof BlockEntity own ? own
					: found instanceof CompoundContainer compound && ((CompoundContainerAccessor) compound).afterburner$first() instanceof BlockEntity half ? half : null;
			if (entity != null && watchable(entity)) sleeper.afterburner$saw(above, entity);
		}
		return found;
	}

	public static void watch(BlockEntity entity, HopperBlockEntity hopper) {
		Watched watched = (Watched) entity;
		List<HopperBlockEntity> watchers = watched.afterburner$watchers();
		if (watchers == null) watched.afterburner$watchers(watchers = new ArrayList<>(2));
		for (int i = 0; i < watchers.size(); i++) {
			if (watchers.get(i) == hopper) return;
		}
		watchers.add(hopper);
	}

	public static void unwatch(BlockEntity entity, HopperBlockEntity hopper) {
		Watched watched = (Watched) entity;
		List<HopperBlockEntity> watchers = watched.afterburner$watchers();
		if (watchers == null) return;
		for (int i = 0; i < watchers.size(); i++) {
			if (watchers.get(i) == hopper) {
				watchers.remove(i);
				break;
			}
		}
		if (watchers.isEmpty()) watched.afterburner$watchers(null);
	}

	private static boolean watchable(BlockEntity entity) {
		Class<?> c = entity.getClass();
		return c == ChestBlockEntity.class || c == TrappedChestBlockEntity.class || c == BarrelBlockEntity.class || c == ShulkerBoxBlockEntity.class
				|| c == HopperBlockEntity.class || c == DispenserBlockEntity.class || c == DropperBlockEntity.class || c == FurnaceBlockEntity.class
				|| c == BlastFurnaceBlockEntity.class || c == SmokerBlockEntity.class || c == BrewingStandBlockEntity.class;
	}

	public static void wrong(HopperBlockEntity hopper) {
		if (SleepingBlockEntity.WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Sleep check failed: hopper @ {} slept with items to move", hopper.getBlockPos());
		}
	}
}
