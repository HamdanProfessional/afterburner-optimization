package com.afterburner.tick;

import com.afterburner.Afterburner;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public interface SleepingBlockEntity {
	boolean CHECK = Boolean.getBoolean("afterburner.checkSleep");
	AtomicLong WRONG = new AtomicLong();
	AtomicInteger EPOCH = new AtomicInteger(1);

	int HEARTBEAT_TICKS = 100;

	boolean afterburner$asleep();

	void afterburner$setAsleep(boolean asleep);

	boolean afterburner$stillIdle();

	static boolean sleeps(BlockEntity entity) {
		Class<?> c = entity.getClass();
		return c == FurnaceBlockEntity.class || c == BlastFurnaceBlockEntity.class || c == SmokerBlockEntity.class || c == CampfireBlockEntity.class
				|| c == BrewingStandBlockEntity.class;
	}

	static void wrong(BlockEntity entity) {
		if (WRONG.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Sleep check failed: {} @ {} slept with work to do", BlockEntityType.getKey(entity.getType()), entity.getBlockPos());
		}
	}
}
