package com.afterburner.mixin.spawn;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.spawn.SpawnCosts;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SerializableChunkData.class)
public abstract class SpawnBiomesReadMixin {
	@ModifyReturnValue(method = "read", at = @At("RETURN"))
	private static ProtoChunk afterburner$read(ProtoChunk chunk, @Local(argsOnly = true) ServerLevel level) {
		if (MixinFailures.failed(Features.FAST_SPAWNING)) return chunk;
		SpawnCosts.arrived(level, chunk);
		return chunk;
	}
}
