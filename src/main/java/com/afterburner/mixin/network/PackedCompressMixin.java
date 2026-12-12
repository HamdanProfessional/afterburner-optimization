package com.afterburner.mixin.network;

import com.afterburner.network.PackedPackets;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.zip.Deflater;
import net.minecraft.network.NettyCompressionEncoder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = NettyCompressionEncoder.class, priority = 900)
public abstract class PackedCompressMixin {
	@Shadow
	@Final
	private byte[] buffer;
	@Shadow
	@Final
	private Deflater deflater;
	@Shadow
	private int threshold;

	@Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Lio/netty/buffer/ByteBuf;)V",
			at = @At("HEAD"), cancellable = true)
	private void ab$shared(ChannelHandlerContext ctx, ByteBuf in, ByteBuf out, CallbackInfo ci) {
		if (PackedPackets.pack(in, out, threshold, deflater, buffer)) ci.cancel();
	}
}
