package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.BakedChests;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BellBlockEntity.class)
public class BellStillMixin implements BakedChests.Chest, BakedChests.Lid {
	@Unique
	private boolean afterburner$drawn;

	@Override
	public BakedChests.Lid afterburner$lid() {
		return this;
	}

	@Override
	public boolean afterburner$still() {
		return !((BellBlockEntity) (Object) this).shaking;
	}

	@Override
	public boolean afterburner$drawn() {
		return afterburner$drawn;
	}

	@Override
	public void afterburner$setDrawn(boolean drawn) {
		afterburner$drawn = drawn;
	}

	@Inject(method = "clientTick", at = @At("RETURN"))
	private static void afterburner$swung(Level level, BlockPos pos, BlockState state, BellBlockEntity bell, CallbackInfo ci) {
		if (!MixinFailures.failed(Features.BAKED_CHESTS)) BakedChests.sync(bell);
	}

	@Inject(method = "triggerEvent", at = @At("RETURN"))
	private void afterburner$rung(int id, int value, CallbackInfoReturnable<Boolean> cir) {
		if (!MixinFailures.failed(Features.BAKED_CHESTS)) BakedChests.sync((BellBlockEntity) (Object) this);
	}
}
