package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.TickingSections;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerLevel.class)
public abstract class RandomTickLevelMixin implements TickingSections.Quiet {
	@Unique
	private @Nullable LevelChunkSection afterburner$quiet;

	@ModifyExpressionValue(method = "tickChunk",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunk;getSections()[Lnet/minecraft/world/level/chunk/LevelChunkSection;"))
	private LevelChunkSection[] afterburner$tickingSections(LevelChunkSection[] sections, @Local(argsOnly = true) LevelChunk chunk) {
		if (MixinFailures.failed(Features.FAST_CHUNK_TICKS)) return sections;
		return TickingSections.pick(sections, chunk);
	}

	@WrapOperation(method = "tickChunk",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getFluidState()Lnet/minecraft/world/level/material/FluidState;"))
	private FluidState afterburner$fluidOfRandomBlock(BlockState state, Operation<FluidState> original, @Local LevelChunkSection section) {
		if (MixinFailures.failed(Features.FAST_CHUNK_TICKS)) return original.call(state);
		if (section.isRandomlyTickingFluids()) return original.call(state);
		if (TickingSections.CHECK) TickingSections.checkNoTickingFluid(original.call(state).isRandomlyTicking());
		return Fluids.EMPTY.defaultFluidState();
	}

	@Override
	public LevelChunkSection afterburner$quietSection() {
		LevelChunkSection quiet = afterburner$quiet;
		if (quiet == null) {
			afterburner$quiet = quiet = new LevelChunkSection(((ServerLevel) (Object) this).registryAccess().registryOrThrow(Registries.BIOME));
		}
		return quiet;
	}
}
