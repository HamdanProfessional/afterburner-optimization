package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkPackets;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
public abstract class SharedChunkStampMixin implements ChunkPackets.Shared {
	@Unique
	private volatile long afterburner$stamp = ChunkPackets.nextStamp();
	@Unique
	private @Nullable ClientboundLevelChunkWithLightPacket afterburner$packet;
	@Unique
	private long afterburner$packetStamp;
	@Unique
	private int afterburner$packetTick;

	@Inject(method = "markUnsaved", at = @At("HEAD"))
	private void afterburner$changedHere(CallbackInfo ci) {
		if (MixinFailures.failed(Features.SHARED_CHUNK_PACKETS)) return;
		afterburner$stamp = ChunkPackets.nextStamp();
	}

	@Override
	public void afterburner$changed() {
		afterburner$stamp = ChunkPackets.nextStamp();
	}

	@Override
	public long afterburner$stamp() {
		return afterburner$stamp;
	}

	@Override
	public @Nullable ClientboundLevelChunkWithLightPacket afterburner$packet() {
		return afterburner$packet;
	}

	@Override
	public long afterburner$packetStamp() {
		return afterburner$packetStamp;
	}

	@Override
	public int afterburner$packetTick() {
		return afterburner$packetTick;
	}

	@Override
	public void afterburner$keep(@Nullable ClientboundLevelChunkWithLightPacket packet, long stamp, int tick) {
		afterburner$packet = packet;
		afterburner$packetStamp = stamp;
		afterburner$packetTick = tick;
	}
}
