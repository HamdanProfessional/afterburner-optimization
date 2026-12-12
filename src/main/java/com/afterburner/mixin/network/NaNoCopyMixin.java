package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.NaDeflate;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.CompressionEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.zip.Deflater;

@Mixin(CompressionEncoder.class)
public abstract class NaNoCopyMixin {
	@Shadow
	private int threshold;
	@Shadow
	private Deflater deflater;

	@WrapMethod(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Lio/netty/buffer/ByteBuf;)V")
	private void afterburner$noCopy(ChannelHandlerContext ctx, ByteBuf uncompressed, ByteBuf out, Operation<Void> original) {
		int length = uncompressed.readableBytes();
		if (MixinFailures.failed(Features.PACK_NO_COPY) || length < threshold || length > 8388608) {
			original.call(ctx, uncompressed, out);
			return;
		}
		NaDeflate.noCopy(deflater, uncompressed, out);
	}
}
