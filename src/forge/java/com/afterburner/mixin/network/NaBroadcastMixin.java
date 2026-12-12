package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.PackedChunks;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(ChunkHolder.class)
public abstract class NaBroadcastMixin {
	@Inject(method = "broadcast(Ljava/util/List;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
	private void afterburner$mark(List<ServerPlayer> players, Packet<?> packet, CallbackInfo ci) {
		if (MixinFailures.failed(Features.SHARED_BROADCAST)) return;
		if (players.size() > 1 && packet instanceof PackedChunks.Packable p) p.afterburner$markShared();
	}
}
