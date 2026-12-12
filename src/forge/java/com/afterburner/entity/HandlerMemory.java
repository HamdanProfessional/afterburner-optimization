package com.afterburner.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.apache.commons.lang3.tuple.Pair;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

public final class HandlerMemory {
	public interface Remembered {
		@Nullable Found afterburner$handler(boolean above);

		void afterburner$handler(boolean above, @Nullable Found found);
	}

	public record Found(BlockPos pos, BlockState state, BlockEntity entity, LazyOptional<?> capability,
			Optional<Pair<IItemHandler, Object>> result) {
	}

	private HandlerMemory() {
	}

	public static @Nullable Optional<Pair<IItemHandler, Object>> recall(Level level, Remembered hopper, boolean above, BlockPos pos) {
		Found found = hopper.afterburner$handler(above);
		if (found == null || !found.pos.equals(pos)) return null;
		if (found.entity.isRemoved() || !found.capability.isPresent() || level.getBlockState(pos) != found.state) return null;
		return found.result;
	}

	public static void remember(Level level, Remembered hopper, boolean above, BlockPos pos, Direction side, Optional<Pair<IItemHandler, Object>> result) {
		hopper.afterburner$handler(above, null);
		if (result.isEmpty() || !(result.get().getValue() instanceof BlockEntity entity) || !vanilla(entity)) return;
		LazyOptional<IItemHandler> capability = entity.getCapability(ForgeCapabilities.ITEM_HANDLER, side);
		if (!capability.isPresent() || capability.orElse(null) != result.get().getKey()) return;
		hopper.afterburner$handler(above, new Found(pos.immutable(), level.getBlockState(pos), entity, capability, result));
	}

	private static boolean vanilla(BlockEntity entity) {
		return entity instanceof BaseContainerBlockEntity && entity.getClass().getName().startsWith("net.minecraft.");
	}
}
