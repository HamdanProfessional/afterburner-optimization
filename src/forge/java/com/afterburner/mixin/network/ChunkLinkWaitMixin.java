package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkLink;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
public abstract class ChunkLinkWaitMixin {
	@Inject(method = "sendNextChunks", at = @At("HEAD"), cancellable = true)
	private void afterburner$waitForManifest(ServerPlayer player, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		if (ChunkLink.waitingForManifest(player.connection.getConnection().channel())) ci.cancel();
	}
}
