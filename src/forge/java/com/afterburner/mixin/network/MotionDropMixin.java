package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.MotionPackets;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerEntity.class)
public abstract class MotionDropMixin {
	@Shadow
	@Final
	private Entity entity;

	@SuppressWarnings({"rawtypes", "unchecked"})
	@WrapOperation(method = "sendChanges", at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerEntity$Synchronizer;sendToTrackingPlayers(Lnet/minecraft/network/protocol/Packet;)V"),
			@At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerEntity$Synchronizer;sendToTrackingPlayersAndSelf(Lnet/minecraft/network/protocol/Packet;)V")})
	private void afterburner$drop(ServerEntity.Synchronizer synchronizer, Packet packet, Operation<Void> original) {
		if (packet instanceof ClientboundSetEntityMotionPacket && !MixinFailures.failed(Features.ENTITY_MOTION_DROP) && MotionPackets.unused(this.entity)) return;
		original.call(synchronizer, packet);
	}
}
