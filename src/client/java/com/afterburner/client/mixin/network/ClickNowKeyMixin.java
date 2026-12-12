package com.afterburner.client.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.network.ClickNow;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
public abstract class ClickNowKeyMixin {
	@Inject(method = "click", at = @At("TAIL"))
	private static void afterburner$actNow(InputConstants.Key key, CallbackInfo ci) {
		if (MixinFailures.failed(Features.INPUT_AT_PRESS)) return;
		((ClickNow) Minecraft.getInstance()).afterburner$clickNow();
	}
}
