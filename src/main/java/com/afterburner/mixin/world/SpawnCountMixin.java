package com.afterburner.mixin.world;

import com.afterburner.Checks;
import com.afterburner.world.SpawnCensus;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class SpawnCountMixin {
	@Inject(method = "countEntities(Lnet/minecraft/entity/EnumCreatureType;Z)I", at = @At("HEAD"), cancellable = true, remap = false)
	private void ab$census(EnumCreatureType type, boolean forSpawnCount, CallbackInfoReturnable<Integer> cir) {
		if (!forSpawnCount) return;
		World world = (World) (Object) this;
		int count = SpawnCensus.count(world, type);
		if (count < 0) return;
		if (Checks.SPAWN_COUNT.on) {
			int game = SpawnCensus.gameCount(world, type);
			Checks.SPAWN_COUNT.count(game == count, type + ": " + count + " counted, the game counts " + game);
			count = game;
		}
		cir.setReturnValue(count);
	}
}
