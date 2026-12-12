package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.BakedChests;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DecoratedPotBlockEntity.class)
public class PotStillMixin implements BakedChests.Chest, BakedChests.Lid {
	@Unique
	private boolean afterburner$drawn;

	@Override
	public BakedChests.Lid afterburner$lid() {
		return this;
	}

	@Override
	public boolean afterburner$still() {
		DecoratedPotBlockEntity pot = (DecoratedPotBlockEntity) (Object) this;
		Level level = pot.getLevel();
		return pot.lastWobbleStyle == null || level == null || level.getGameTime() - pot.wobbleStartedAtTick >= pot.lastWobbleStyle.duration;
	}

	@Override
	public boolean afterburner$drawn() {
		return afterburner$drawn;
	}

	@Override
	public void afterburner$setDrawn(boolean drawn) {
		afterburner$drawn = drawn;
	}

	@Inject(method = "triggerEvent", at = @At("RETURN"))
	private void afterburner$wobbled(int id, int value, CallbackInfoReturnable<Boolean> cir) {
		if (!MixinFailures.failed(Features.BAKED_CHESTS)) BakedChests.sync((DecoratedPotBlockEntity) (Object) this);
	}

	@Inject(method = "loadAdditional", at = @At("RETURN"))
	private void afterburner$loaded(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
		if (!MixinFailures.failed(Features.BAKED_CHESTS)) BakedChests.changed((DecoratedPotBlockEntity) (Object) this);
	}
}
