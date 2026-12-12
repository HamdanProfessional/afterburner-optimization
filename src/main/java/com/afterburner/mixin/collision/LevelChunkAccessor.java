package com.afterburner.mixin.collision;

import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelChunk.class)
public interface LevelChunkAccessor {
	@Accessor("loaded")
	boolean afterburner$loaded();
}
