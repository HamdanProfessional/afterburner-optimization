package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public abstract class TrackerRangeMixin {
	@Shadow
	@Final
	private Entity entity;
	@Shadow
	@Final
	private Set<ServerPlayerConnection> seenBy;
	@Unique
	private ChunkMap afterburner$chunkMap() {
		return ((ServerLevel) this.entity.level()).getChunkSource().chunkMap;
	}

	@Inject(method = "updatePlayer", at = @At("HEAD"), cancellable = true)
	private void afterburner$skipOutOfView(ServerPlayer player, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_TRACKING)) return;
		if (player == this.entity || this.seenBy.contains(player.connection)) return;
		double dx = player.getX() - this.entity.getX();
		double dz = player.getZ() - this.entity.getZ();
		double viewRange = ((TrackerViewInvoker) afterburner$chunkMap()).afterburner$viewDistance(player) * 16;
		if (dx * dx + dz * dz > viewRange * viewRange) ci.cancel();
	}
}
