package com.afterburner.mixin.network;

import com.afterburner.network.ChunkPackets;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(PlayerChunkMapEntry.class)
public abstract class SharedChunkPacketMixin {
	@Redirect(method = {"sendToPlayers", "sendToPlayer"}, at = @At(value = "NEW",
			target = "(Lnet/minecraft/world/chunk/Chunk;I)Lnet/minecraft/network/play/server/SPacketChunkData;"), require = 0)
	private SPacketChunkData ab$packet(Chunk chunk, int sections) {
		return ChunkPackets.packet(chunk, sections);
	}
}
