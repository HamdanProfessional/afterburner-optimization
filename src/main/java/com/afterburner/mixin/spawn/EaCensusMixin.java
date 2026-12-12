package com.afterburner.mixin.spawn;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.spawn.SpawnCensus;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NaturalSpawner.class)
public abstract class EaCensusMixin {
	@WrapMethod(method = "createState")
	private static NaturalSpawner.SpawnState afterburner$census(int chunks, ServerLevel level, NaturalSpawner.ChunkGetter getter, LocalMobCapCalculator calc,
			Operation<NaturalSpawner.SpawnState> original) {
		if (MixinFailures.failed(Features.SPAWN_CENSUS) || SpawnCensus.bypass()) return original.call(chunks, level, getter, calc);
		boolean check = SpawnCensus.CHECK;
		java.util.Map<Long, int[]> chunksSeen = check ? new java.util.HashMap<>() : null;
		SpawnCensus.Recording other = null;
		NaturalSpawner.SpawnState vanilla = null;
		boolean vanillaFirst = check && (SpawnCensus.ticks() & 1) == 1;
		if (check) {
			other = new SpawnCensus.Recording(((SpawnCensus.Bulk) calc).afterburner$chunkMap());
			if (vanillaFirst) vanilla = SpawnCensus.timedVanilla(original, chunks, level, getter, other);
		}
		long t0 = System.nanoTime();
		NaturalSpawner.SpawnState mine = SpawnCensus.fast(chunks, level, getter, calc, EaSpawnStateInvoker::afterburner$make, chunksSeen);
		if (mine == null) {
			SpawnCensus.slow();
			chunksSeen = null;
			mine = original.call(chunks, level, getter, calc);
		}
		if (check) {
			SpawnCensus.MINE_NANOS.addAndGet(System.nanoTime() - t0);
			if (!vanillaFirst) vanilla = SpawnCensus.timedVanilla(original, chunks, level, getter, other);
			SpawnCensus.compare(mine, calc, chunksSeen, vanilla, other);
			SpawnCensus.report();
		}
		return mine;
	}

	@WrapOperation(method = "createState", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getAllEntities()Ljava/lang/Iterable;"))
	private static Iterable<Entity> afterburner$kept(ServerLevel level, Operation<Iterable<Entity>> original) {
		if (MixinFailures.failed(Features.SPAWN_CENSUS) || SpawnCensus.bypass()) return original.call(level);
		return ((SpawnCensus.Holder) level).afterburner$census().values();
	}
}
