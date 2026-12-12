package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ArrivalStamp;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class AccuratePingMixin {
	@Shadow
	private long keepAliveTime;
	@Shadow
	private boolean keepAlivePending;
	@Shadow
	private long keepAliveChallenge;
	@Shadow
	private int latency;

	@Inject(method = "handleKeepAlive", at = @At("HEAD"), cancellable = true)
	private void afterburner$measureAtArrival(ServerboundKeepAlivePacket packet, CallbackInfo ci) {
		if (MixinFailures.failed(Features.ACCURATE_PING)) return;
		if (this.keepAlivePending && packet.getId() == this.keepAliveChallenge) {
			int time = (int) Math.max(0L, ((ArrivalStamp) packet).afterburner$arrived() - this.keepAliveTime);
			this.latency = (this.latency * 3 + time) / 4;
			this.keepAlivePending = false;
			ci.cancel();
		}
	}
}
