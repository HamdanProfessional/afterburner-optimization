package com.afterburner.mixin.worldgen;

import com.afterburner.worldgen.LazyRings;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

@Mixin(ChunkGeneratorStructureState.class)
public abstract class RingStateMixin implements LazyRings.Owner {
	@Shadow @Final private long concentricRingsSeed;
	@Unique private final LazyRings afterburner$lazyRings = new LazyRings();

	@Override
	public LazyRings afterburner$lazyRings() {
		return afterburner$lazyRings;
	}

	@ModifyArg(method = "generateRingPositions", at = @At(value = "INVOKE",
			target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"), index = 0)
	private Supplier<ChunkPos> afterburner$search(Supplier<ChunkPos> search) {
		return LazyRings.search(search);
	}

	@ModifyArg(method = "generateRingPositions", at = @At(value = "INVOKE",
			target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"), index = 1)
	private Executor afterburner$later(Executor workers) {
		return LazyRings.later(workers);
	}

	@WrapMethod(method = "generateRingPositions")
	private CompletableFuture<List<ChunkPos>> afterburner$ring(Holder<StructureSet> set, ConcentricRingsStructurePlacement placement,
			Operation<CompletableFuture<List<ChunkPos>>> original) {
		afterburner$lazyRings.begin(concentricRingsSeed, placement);
		CompletableFuture<List<ChunkPos>> places = null;
		try {
			places = original.call(set, placement);
		} finally {
			places = afterburner$lazyRings.end(placement, places);
		}
		return places;
	}

	@Inject(method = "getRingPositionsFor", at = @At("HEAD"))
	private void afterburner$hurry(ConcentricRingsStructurePlacement placement, CallbackInfoReturnable<List<ChunkPos>> cir) {
		afterburner$lazyRings.hurry();
	}
}
