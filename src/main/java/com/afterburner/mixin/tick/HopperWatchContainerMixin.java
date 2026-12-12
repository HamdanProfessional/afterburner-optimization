package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingHoppers;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BaseContainerBlockEntity.class)
public abstract class HopperWatchContainerMixin {
	@ModifyVariable(method = "removeItemNoUpdate", at = @At("HEAD"), argsOnly = true)
	private int afterburner$taken(int slot) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return slot;
		SleepingHoppers.itemsChanged((BlockEntity) (Object) this);
		return slot;
	}

	@Inject(method = "clearContent", at = @At("HEAD"))
	private void afterburner$cleared(CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return;
		SleepingHoppers.itemsChanged((BlockEntity) (Object) this);
	}
}
