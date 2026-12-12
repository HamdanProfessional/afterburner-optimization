package com.afterburner.collision;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public interface ScBlockScan {
	@Nullable VoxelShape afterburner$nextRaw();

	BlockPos.MutableBlockPos afterburner$scanPos();

	@Nullable VoxelShape afterburner$movedShape();
}
