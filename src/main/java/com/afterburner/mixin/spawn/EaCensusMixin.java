package com.afterburner.mixin.spawn;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.spawn.SpawnCensus;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerChunkCache.class)
public abstract class EaCensusMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@WrapOperation(method = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/NaturalSpawner;createState(ILjava/lang/Iterable;Lnet/minecraft/world/level/NaturalSpawner$ChunkGetter;Lnet/minecraft/world/level/LocalMobCapCalculator;)Lnet/minecraft/world/level/NaturalSpawner$SpawnState;"))
	private NaturalSpawner.SpawnState afterburner$census(int chunks, Iterable<Entity> all, NaturalSpawner.ChunkGetter getter, LocalMobCapCalculator calc,
			Operation<NaturalSpawner.SpawnState> original) {
		if (MixinFailures.failed(Features.SPAWN_CENSUS) || SpawnCensus.bypass() || !(level instanceof SpawnCensus.Holder holder)) return original.call(chunks, all, getter, calc);
		boolean check = SpawnCensus.CHECK;
		java.util.Map<Long, int[]> chunksSeen = check ? new java.util.HashMap<>() : null;
		SpawnCensus.Recording other = null;
		NaturalSpawner.SpawnState vanilla = null;
		boolean vanillaFirst = check && (SpawnCensus.ticks() & 1) == 1;
		if (check) {
			other = new SpawnCensus.Recording(((SpawnCensus.Bulk) calc).afterburner$chunkMap());
			if (vanillaFirst) vanilla = SpawnCensus.timedVanilla(original, chunks, all, getter, other);
		}
		long t0 = System.nanoTime();
		NaturalSpawner.SpawnState mine = SpawnCensus.fast(chunks, level, getter, calc, EaSpawnStateInvoker::afterburner$make, chunksSeen);
		if (mine == null) {
			SpawnCensus.slow();
			chunksSeen = null;
			mine = original.call(chunks, holder.afterburner$census().values(), getter, calc);
		}
		if (check) {
			SpawnCensus.MINE_NANOS.addAndGet(System.nanoTime() - t0);
			if (!vanillaFirst) vanilla = SpawnCensus.timedVanilla(original, chunks, all, getter, other);
			SpawnCensus.compare(mine, calc, chunksSeen, vanilla, other);
			SpawnCensus.report();
		}
		return mine;
	}
}
