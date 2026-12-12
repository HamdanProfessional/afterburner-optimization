package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkLink;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.ResourceLocation;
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
		Channel channel = ((ServerCommonPacketListenerImpl) (Object) this).getConnection().channel();
		if (ChunkLink.isHello(payload.type().id())) {
			if (ChunkLink.hello(channel, payload.type().id())) {
				this.player.connection.send(new ClientboundCustomPayloadPacket(new DiscardedPayload(ChunkLink.SECTION_CAPS)));
			}
			ci.cancel();
		} else if (payload instanceof ChunkLink.Message message) {
			ResourceLocation id = message.id();
			if (id.equals(ChunkLink.MANIFEST)) {
				ChunkLink.manifest(channel, message.bytes());
			} else if (id.equals(ChunkLink.SECTION_MANIFEST)) {
				ChunkLink.sectionManifest(channel, message.bytes());
			} else if (id.equals(ChunkLink.SECTION_NEED)) {
				ChunkLink.SectionNeed need = ChunkLink.readSectionNeed(message.bytes());
				if (need != null && ChunkLink.sectionNeed(channel, need.x(), need.z(), need.whole(), need.sections())) afterburner$resend(need.x(), need.z());
			} else if (message.bytes().length == 8) {
				var buffer = Unpooled.wrappedBuffer(message.bytes());
				int x = buffer.readInt(), z = buffer.readInt();
				if (ChunkLink.whole(channel, x, z)) afterburner$resend(x, z);
			}
			ci.cancel();
		}
	}

	@Unique
	private void afterburner$resend(int x, int z) {
		ServerPlayer target = this.player;
		ServerLevel level = target.serverLevel();
		level.getServer().execute(() -> {
			if (!target.getChunkTrackingView().contains(x, z)) return;
			LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
			if (chunk != null) target.connection.send(new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null));
		});
	}
}
