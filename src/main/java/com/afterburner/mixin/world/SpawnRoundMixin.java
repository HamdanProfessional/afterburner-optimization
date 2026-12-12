package com.afterburner.mixin.world;

import com.afterburner.world.SpawnCensus;
import net.minecraft.world.WorldEntitySpawner;
import net.minecraft.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldEntitySpawner.class)
public abstract class SpawnRoundMixin {
	@Inject(method = "findChunksForSpawning", at = @At("HEAD"))
	private void ab$begin(WorldServer world, boolean hostile, boolean peaceful, boolean animals, CallbackInfoReturnable<Integer> cir) {
		SpawnCensus.begin(world);
	}

	@Inject(method = "findChunksForSpawning", at = @At("RETURN"))
	private void ab$end(WorldServer world, boolean hostile, boolean peaceful, boolean animals, CallbackInfoReturnable<Integer> cir) {
		SpawnCensus.end();
	}
}
