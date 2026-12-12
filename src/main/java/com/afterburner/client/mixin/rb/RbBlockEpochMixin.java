package com.afterburner.client.mixin.rb;

import com.afterburner.client.render.ShadowCells;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
public abstract class RbBlockEpochMixin {
	@Shadow
	@org.spongepowered.asm.mixin.Final
	private Level level;

	@ModifyVariable(method = "setBlockState", at = @At("HEAD"), argsOnly = true)
	private BlockPos afterburner$blockWritten(BlockPos pos) {
		if (level.isClientSide()) ShadowCells.blockEpoch++;
		return pos;
	}

	@Inject(method = "replaceWithPacketData", at = @At("HEAD"))
	private void afterburner$packetData(CallbackInfo ci) {
		if (level.isClientSide()) ShadowCells.blockEpoch++;
	}
}
