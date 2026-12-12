package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.SectionSnapshots;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.chunk.SectionCopy;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionCopy.class)
public class SectionCopyMixin {
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/PalettedContainer;copy()Lnet/minecraft/world/level/chunk/PalettedContainer;"))
	private PalettedContainer<BlockState> afterburner$reuse(PalettedContainer<BlockState> states, Operation<PalettedContainer<BlockState>> original) {
		if (MixinFailures.failed(Features.SECTION_COPY_REUSE)) return original.call(states);
		return SectionSnapshots.copyOf(states);
	}
}
