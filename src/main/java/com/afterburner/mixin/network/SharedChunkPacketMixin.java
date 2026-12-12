package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkPackets;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.BitSet;

@Mixin(PlayerChunkSender.class)
public abstract class SharedChunkPacketMixin {
	@WrapOperation(method = "sendChunk", at = @At(value = "NEW",
			target = "(Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/lighting/LevelLightEngine;Ljava/util/BitSet;Ljava/util/BitSet;)Lnet/minecraft/network/protocol/game/ClientboundLevelChunkWithLightPacket;"))
	private static ClientboundLevelChunkWithLightPacket afterburner$shared(LevelChunk chunk, LevelLightEngine light, BitSet sky, BitSet block,
			Operation<ClientboundLevelChunkWithLightPacket> original, @Local(argsOnly = true) ServerLevel level) {
		if (MixinFailures.failed(Features.SHARED_CHUNK_PACKETS)) return original.call(chunk, light, sky, block);
		if (sky != null || block != null) return original.call(chunk, light, sky, block);
		return ChunkPackets.packet(level, chunk, () -> original.call(chunk, light, sky, block));
	}
}
