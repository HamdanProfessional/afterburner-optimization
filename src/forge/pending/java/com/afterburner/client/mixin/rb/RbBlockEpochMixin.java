package com.afterburner.client.mixin.rb;

import com.afterburner.client.render.ShadowCells;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class RbBlockEpochMixin {
	@Shadow
	@org.spongepowered.asm.mixin.Final
	private Level level;

	@Inject(method = "setBlockState", at = @At("HEAD"))
	private void afterburner$blockWritten(CallbackInfoReturnable<net.minecraft.world.level.block.state.BlockState> cir) {
		if (level.isClientSide()) ShadowCells.blockEpoch++;
	}

	@Inject(method = "replaceWithPacketData", at = @At("HEAD"))
	private void afterburner$packetData(CallbackInfo ci) {
		if (level.isClientSide()) ShadowCells.blockEpoch++;
	}
}
