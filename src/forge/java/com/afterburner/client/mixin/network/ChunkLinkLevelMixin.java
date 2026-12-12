package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.ChunkLinkClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ChunkLinkLevelMixin {
	@Inject(method = "setLevel", at = @At("TAIL"))
	private void afterburner$levelChanged(ClientLevel level, ReceivingLevelScreen.Reason reason, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_CACHE)) return;
		ChunkLinkClient.levelChanged((Minecraft) (Object) this);
	}
}
