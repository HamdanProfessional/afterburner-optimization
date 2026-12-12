package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.SlowParticles;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public abstract class SlowParticlesMixin {
	@Inject(method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z", at = @At("HEAD"), cancellable = true)
	private void afterburner$slow(ServerPlayer player, boolean overrideLimiter, double x, double y, double z, Packet<?> packet, CallbackInfoReturnable<Boolean> cir) {
		if (MixinFailures.failed(Features.SLOW_PARTICLES)) return;
		if (SlowParticles.drop(player, packet)) cir.setReturnValue(false);
	}
}
