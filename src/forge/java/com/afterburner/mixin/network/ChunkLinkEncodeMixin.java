package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkLink;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.VarInt;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PacketEncoder.class, priority = 900)
public abstract class ChunkLinkEncodeMixin {
	@Shadow
	@Final
	@SuppressWarnings("rawtypes")
	private ProtocolInfo protocolInfo;
	@Unique
	private int afterburner$customPayloadId = -1;

	@Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V", at = @At("TAIL"))
	@SuppressWarnings({"unchecked", "rawtypes"})
	private void afterburner$link(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf output, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		ChunkLink.noFrame();
		if (!(packet instanceof ClientboundLevelChunkWithLightPacket chunk)) return;
		int mode = ChunkLink.mode(ctx.channel());
		if (mode < 0) return;
		if (this.afterburner$customPayloadId < 0) {
			ByteBuf sample = Unpooled.buffer();
			this.protocolInfo.codec().encode(sample, new ClientboundCustomPayloadPacket(new BrandPayload("")));
			this.afterburner$customPayloadId = VarInt.read(sample);
		}
		ChunkLink.rewrite(ctx.channel(), output, chunk, this.afterburner$customPayloadId, mode);
	}
}
