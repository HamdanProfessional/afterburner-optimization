package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkLink;
import io.netty.channel.Channel;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ChunkLinkHelloMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
	private void afterburner$hello(ServerboundCustomPayloadPacket packet, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		var payload = packet.payload();
		Channel channel = ((ServerCommonPacketListenerImpl) (Object) this).connection.channel;
		if (ChunkLink.isHello(payload.type().id())) {
			if (ChunkLink.hello(channel, payload.type().id()) && ServerPlayNetworking.canSend(this.player, ChunkLink.SectionCaps.TYPE)) {
				ServerPlayNetworking.send(this.player, new ChunkLink.SectionCaps());
			}
			ci.cancel();
		} else if (payload instanceof ChunkLink.SectionManifest manifest) {
			ChunkLink.sectionManifest(channel, manifest.bytes());
			ci.cancel();
		} else if (payload instanceof ChunkLink.SectionNeed need) {
			int x = need.x(), z = need.z();
			if (ChunkLink.sectionNeed(channel, x, z, need.whole(), need.sections())) afterburner$resend(x, z);
			ci.cancel();
		} else if (payload instanceof ChunkLink.Manifest manifest) {
			ChunkLink.manifest(channel, manifest.bytes());
			ci.cancel();
		} else if (payload instanceof ChunkLink.Need need) {
			int x = need.x(), z = need.z();
			if (ChunkLink.whole(channel, x, z)) afterburner$resend(x, z);
			ci.cancel();
		}
	}

	@Unique
	private void afterburner$resend(int x, int z) {
		ServerPlayer target = this.player;
		ServerLevel level = target.level();
		level.getServer().execute(() -> {
			if (!target.getChunkTrackingView().contains(x, z)) return;
			LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
			if (chunk != null) target.connection.send(new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null));
		});
	}
}
