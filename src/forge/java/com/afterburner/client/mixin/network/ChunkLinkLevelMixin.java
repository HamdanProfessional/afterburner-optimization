package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.ChunkLinkClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ChunkLinkLevelMixin {
	@Inject(method = "handleLogin", at = @At("TAIL"))
	private void afterburner$joined(ClientboundLoginPacket packet, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		ChunkLinkClient.joined(Minecraft.getInstance(), (ClientPacketListener) (Object) this);
	}

	@Inject(method = "handleRespawn", at = @At("TAIL"))
	private void afterburner$levelChanged(ClientboundRespawnPacket packet, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		ChunkLinkClient.levelChanged(Minecraft.getInstance());
	}
}
