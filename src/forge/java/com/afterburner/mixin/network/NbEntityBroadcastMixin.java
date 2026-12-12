package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.PackedChunks;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerPlayerConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class NbEntityBroadcastMixin {
	@Shadow
	private Set<ServerPlayerConnection> seenBy;

	@Inject(method = "sendToTrackingPlayers(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
	private void afterburner$mark(Packet<?> packet, CallbackInfo ci) {
		if (MixinFailures.failed(Features.SHARED_ENTITY_PACKETS)) return;
		if (seenBy.size() > 1 && packet instanceof PackedChunks.Packable p) p.afterburner$markShared();
	}
}
