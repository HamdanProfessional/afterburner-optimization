package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.BakedChests;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnderChestBlockEntity.class)
public class EnderChestLidMixin implements BakedChests.Chest {
	@Shadow
	@Final
	private ChestLidController chestLidController;
	@Unique
	private boolean afterburner$drawn;

	@Override
	public BakedChests.Lid afterburner$lid() {
		return (BakedChests.Lid) chestLidController;
	}

	@Override
	public boolean afterburner$drawn() {
		return afterburner$drawn;
	}

	@Override
	public void afterburner$setDrawn(boolean drawn) {
		afterburner$drawn = drawn;
	}

	@Inject(method = "lidAnimateTick", at = @At("RETURN"))
	private static void afterburner$lidMoved(Level level, BlockPos pos, BlockState state, EnderChestBlockEntity chest, CallbackInfo ci) {
		if (!MixinFailures.failed(Features.BAKED_CHESTS)) BakedChests.sync(chest);
	}

	@Inject(method = "triggerEvent", at = @At("RETURN"))
	private void afterburner$openersChanged(int id, int value, CallbackInfoReturnable<Boolean> cir) {
		if (!MixinFailures.failed(Features.BAKED_CHESTS)) BakedChests.sync((EnderChestBlockEntity) (Object) this);
	}
}
