package com.afterburner.bench.mixin.client;

import com.afterburner.bench.client.PingProbe;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class PacketSendProbeMixin {
	@Inject(method = "send", at = @At("HEAD"))
	private void afterburner$probe(Packet<?> packet, CallbackInfo ci) {
		PingProbe.sent(packet);
	}
}
