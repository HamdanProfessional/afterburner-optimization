package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Comparator;
import java.util.function.ToIntFunction;

@Mixin(PlayerChunkSender.class)
public abstract class ChunkOrderMixin {
	@Shadow
	@Final
	private boolean memoryConnection;
	@Unique
	private double afterburner$x, afterburner$z, afterburner$lookX, afterburner$lookZ;
	@Unique
	private boolean afterburner$aimed;

	@Inject(method = "sendNextChunks", at = @At("HEAD"))
	private void afterburner$aim(ServerPlayer player, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_ORDER)) return;
		this.afterburner$x = player.getX() / 16.0;
		this.afterburner$z = player.getZ() / 16.0;
		float yaw = player.getYRot() * ((float) Math.PI / 180F);
		this.afterburner$aimed = Math.abs(player.getXRot()) < 75.0F;
		this.afterburner$lookX = -Math.sin(yaw);
		this.afterburner$lookZ = Math.cos(yaw);
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	@WrapOperation(method = "collectChunksToSend", at = @At(value = "INVOKE", target = "Ljava/util/Comparator;comparingInt(Ljava/util/function/ToIntFunction;)Ljava/util/Comparator;"))
	private Comparator afterburner$order(ToIntFunction vanilla, Operation<Comparator> original) {
		if (MixinFailures.failed(Features.CHUNK_ORDER) || this.memoryConnection || !this.afterburner$aimed) return original.call(vanilla);
		ToIntFunction<Object> inFront = place -> {
			int x, z;
			if (place instanceof Long packed) {
				x = ChunkPos.getX(packed);
				z = ChunkPos.getZ(packed);
			} else if (place instanceof LevelChunk chunk) {
				x = chunk.getPos().x();
				z = chunk.getPos().z();
			} else {
				return vanilla.applyAsInt(place);
			}
			return this.afterburner$score(x, z);
		};
		return original.call(inFront);
	}

	@Unique
	private int afterburner$score(int chunkX, int chunkZ) {
		double dx = chunkX + 0.5 - this.afterburner$x, dz = chunkZ + 0.5 - this.afterburner$z;
		double distance = dx * dx + dz * dz;
		double along = dx * this.afterburner$lookX + dz * this.afterburner$lookZ;
		if (distance > 4.0 && along > 0.0 && along * along > 0.25 * distance) distance *= 0.5;
		return (int) (distance * 16.0);
	}
}
