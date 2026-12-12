package com.afterburner.client.mixin.perf;

import com.afterburner.client.perf.LightChecksum;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public class RfLightCheckMixin {
	@Inject(method = "update", at = @At("RETURN"))
	private void afterburner$check(CallbackInfo ci) {
		if (LightChecksum.CHECK) LightChecksum.onFrame((ClientLevel) (Object) this);
	}
}
