package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.SlowLinks;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.CompressionEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.zip.Deflater;

@Mixin(CompressionEncoder.class)
public abstract class SlowLinkPackMixin {
	@Shadow
	private Deflater deflater;

	@Inject(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Lio/netty/buffer/ByteBuf;)V", at = @At("HEAD"))
	private void afterburner$level(ChannelHandlerContext ctx, ByteBuf uncompressed, ByteBuf out, CallbackInfo ci) {
		if (MixinFailures.failed(Features.SLOW_LINKS)) return;
		this.deflater.setLevel(SlowLinks.slow(ctx.channel()) ? Deflater.BEST_COMPRESSION : SlowLinks.defaultLevel());
	}
}
