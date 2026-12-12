package com.afterburner.mixin.forge;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityFluidInteraction.class)
public abstract class FluidPushMemoMixin {
	@Unique
	private @Nullable BlockPos afterburner$flowPos;
	@Unique
	private long afterburner$flowAt;
	@Unique
	private @Nullable FluidState afterburner$flowState;
	@Unique
	private @Nullable Vec3 afterburner$flow;

	@WrapOperation(method = "update", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/material/FluidState;getFlow(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 afterburner$flowOnce(FluidState state, BlockGetter level, BlockPos pos, Entity entity, Operation<Vec3> original) {
		if (MixinFailures.failed(Features.FAST_FLUID_PUSH)) return original.call(state, level, pos, entity);
		long at = pos.asLong();
		if (pos == this.afterburner$flowPos && at == this.afterburner$flowAt && state == this.afterburner$flowState) return this.afterburner$flow;
		Vec3 flow = original.call(state, level, pos, entity);
		this.afterburner$flowPos = pos;
		this.afterburner$flowAt = at;
		this.afterburner$flowState = state;
		this.afterburner$flow = flow;
		return flow;
	}
}
