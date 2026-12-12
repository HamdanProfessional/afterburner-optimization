package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.LightResend;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
public abstract class NlLightSendMixin {
	@Inject(method = "sendChunk", at = @At("HEAD"))
	private static void afterburner$forget(ServerGamePacketListenerImpl connection, ServerLevel level, LevelChunk chunk, CallbackInfo ci) {
		if (MixinFailures.failed(Features.LIGHT_RESEND)) return;
		ChunkHolder holder = ((ChunkMapAccessor) level.getChunkSource().chunkMap).afterburner$visibleChunk(chunk.getPos().toLong());
		if (holder instanceof LightResend.Kept kept) LightResend.forget(kept);
	}
}
