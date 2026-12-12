package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.NetMeter;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PacketEncoder.class)
public abstract class PacketMeterMixin {
	@Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V", at = @At("TAIL"))
	private void afterburner$count(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf output, CallbackInfo ci) {
		if (MixinFailures.failed(Features.NET_METER)) return;
		NetMeter.written(ctx.channel(), packet.type(), output.readableBytes());
		if (NetMeter.SPLIT_LIGHT && packet instanceof ClientboundLevelChunkWithLightPacket chunk) NetMeter.splitLight(output, chunk);
	}
}
