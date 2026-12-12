package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.protocol.game.MovementPacket;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoveSimulationType;
import net.minecraft.world.entity.PositionPath;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerEntity.class)
public abstract class StillPositionsMixin {
	@Shadow
	@Final
	private Entity entity;
	@Shadow
	@Final
	private VecDeltaCodec positionCodec;

	@SuppressWarnings({"rawtypes", "unchecked"})
	@WrapOperation(method = "sendChanges", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerEntity;createMovePacket(Lnet/minecraft/world/entity/PositionPath;BBZZ)Lnet/minecraft/network/protocol/game/MovementPacket;"))
	private MovementPacket afterburner$still(ServerEntity self, PositionPath path, byte yRot, byte xRot, boolean sendPosition, boolean sendRotation, Operation<MovementPacket> original) {
		if (sendPosition && !MixinFailures.failed(Features.STILL_POSITIONS) && path instanceof PositionPath.Linear
				&& this.entity.getMoveSimulationType() == MoveSimulationType.AUTHORITATIVE_SIDE
				&& this.positionCodec.delta(path.endPosition()).lengthSqr() == 0.0) {
			sendPosition = false;
		}
		return original.call(self, path, yRot, xRot, sendPosition, sendRotation);
	}
}
