package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.BakedChests;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShulkerBoxBlockEntity.class)
public class ShulkerLidMixin implements BakedChests.Chest, BakedChests.Lid {
	@Shadow
	private ShulkerBoxBlockEntity.AnimationStatus animationStatus;
	@Shadow
	private float progress;
	@Shadow
	private float progressOld;
	@Unique
	private boolean afterburner$drawn;

	@Override
	public BakedChests.Lid afterburner$lid() {
		return this;
	}

	@Override
	public boolean afterburner$still() {
		return animationStatus == ShulkerBoxBlockEntity.AnimationStatus.CLOSED && progress == 0.0f && progressOld == 0.0f;
	}

	@Override
	public boolean afterburner$drawn() {
		return afterburner$drawn;
	}

	@Override
	public void afterburner$setDrawn(boolean drawn) {
		afterburner$drawn = drawn;
	}

	@Inject(method = "tick", at = @At("RETURN"))
	private static void afterburner$lidMoved(Level level, BlockPos pos, BlockState state, ShulkerBoxBlockEntity box, CallbackInfo ci) {
		if (!MixinFailures.failed(Features.BAKED_CHESTS)) BakedChests.sync(box);
	}

	@Inject(method = "triggerEvent", at = @At("RETURN"))
	private void afterburner$openersChanged(int id, int value, CallbackInfoReturnable<Boolean> cir) {
		if (!MixinFailures.failed(Features.BAKED_CHESTS)) BakedChests.sync((ShulkerBoxBlockEntity) (Object) this);
	}
}
