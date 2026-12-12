package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.SlowLinks;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.objectweb.asm.Opcodes;

@Mixin(ServerEntity.class)
public abstract class FarEntityUpdatesMixin {
	@Unique
	private static final double NEAR = 32.0, FAR = 64.0;
	@Shadow
	@Final
	private Entity entity;
	@Shadow
	@Final
	private ServerEntity.Synchronizer synchronizer;
	@Shadow
	private int tickCount;

	@ModifyExpressionValue(method = "sendChanges", at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ServerEntity;updateInterval:I", opcode = Opcodes.GETFIELD))
	private int afterburner$far(int interval) {
		int tick = this.tickCount;
		if (interval <= 0 || tick % interval != 0 || MixinFailures.failed(Features.FAR_ENTITY_UPDATES) || !SlowLinks.any()) return interval;
		if (tick % 12 == 0) return interval;
		double nearest = this.afterburner$nearest();
		if (nearest <= NEAR || tick % 6 == 0 && nearest <= FAR) return interval;
		return tick + 1;
	}

	@Unique
	private double afterburner$nearest() {
		if (!(this.synchronizer instanceof TrackedSeenAccessor tracked)) return 0.0;
		double nearest = Double.MAX_VALUE;
		for (ServerPlayerConnection connection : tracked.afterburner$seenBy()) {
			ServerPlayer player = connection.getPlayer();
			if (!SlowLinks.slow(player.connection.getConnection().channel())) return 0.0;
			nearest = Math.min(nearest, player.distanceToSqr(this.entity));
		}
		return nearest == Double.MAX_VALUE ? 0.0 : Math.sqrt(nearest);
	}
}
