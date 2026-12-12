package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.NetMeter;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.VarInt;
import net.minecraft.network.Varint21LengthFieldPrepender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Varint21LengthFieldPrepender.class)
public abstract class WireMeterMixin {
	@Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Lio/netty/buffer/ByteBuf;)V", at = @At("HEAD"))
	private void afterburner$count(ChannelHandlerContext ctx, ByteBuf msg, ByteBuf out, CallbackInfo ci) {
		if (MixinFailures.failed(Features.NET_METER)) return;
		int length = msg.readableBytes();
		NetMeter.sent(length + VarInt.getByteSize(length));
	}
}
