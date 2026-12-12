package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.BakedChests;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public class ChestBreakMixin {
	@Inject(method = "destroyBlockProgress", at = @At("RETURN"))
	private void afterburner$breaking(int breaker, BlockPos pos, int progress, CallbackInfo ci) {
		if (!MixinFailures.failed(Features.BAKED_CHESTS)) BakedChests.breaking((ClientLevel) (Object) this, breaker, pos, progress);
	}
}
