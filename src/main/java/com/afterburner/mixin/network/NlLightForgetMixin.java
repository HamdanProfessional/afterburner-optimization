package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.LightResend;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.BitSet;

@Mixin(ClientboundLevelChunkWithLightPacket.class)
public abstract class NlLightForgetMixin {
	@Inject(method = "<init>(Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/lighting/LevelLightEngine;Ljava/util/BitSet;Ljava/util/BitSet;)V",
			at = @At("HEAD"))
	private static void afterburner$forget(LevelChunk chunk, LevelLightEngine engine, BitSet sky, BitSet block, CallbackInfo ci) {
		if (MixinFailures.failed(Features.LIGHT_RESEND)) return;
		Level level = chunk.getLevel();
		if (level instanceof ServerLevel server) {
			ChunkHolder holder = ((ChunkMapAccessor) server.getChunkSource().chunkMap).afterburner$visibleChunk(chunk.getPos().toLong());
			if (holder instanceof LightResend.Kept kept) LightResend.forget(kept);
		}
	}
}
