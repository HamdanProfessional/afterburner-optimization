package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class TrackerRangeMixin {
	@Shadow
	@Final
	private Set<ServerPlayerConnection> seenBy;

	@Inject(method = "updatePlayer", cancellable = true,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap$TrackedEntity;getEffectiveRange()I"))
	private void afterburner$skipOutOfView(ServerPlayer player, CallbackInfo ci, @Local(ordinal = 0) Vec3 offset, @Local(ordinal = 0) int viewDistance) {
		if (MixinFailures.failed(Features.FAST_TRACKING)) return;
		if (this.seenBy.contains(player.connection)) return;
		double viewRange = viewDistance * 16;
		if (offset.x * offset.x + offset.z * offset.z > viewRange * viewRange) ci.cancel();
	}
}
