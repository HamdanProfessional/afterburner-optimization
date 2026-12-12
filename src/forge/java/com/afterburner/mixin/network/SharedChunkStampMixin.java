package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkPackets;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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

	@Inject(method = "setBlockState", at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/chunk/LevelChunk;unsaved:Z", opcode = Opcodes.PUTFIELD))
	private void afterburner$blockChanged(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> cir) {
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
