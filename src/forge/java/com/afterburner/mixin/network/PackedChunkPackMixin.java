package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkLink;
import com.afterburner.network.NaDeflate;
import com.afterburner.network.PackedChunks;
import com.afterburner.network.SlowLinks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.CompressionEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.zip.Deflater;

@Mixin(CompressionEncoder.class)
public abstract class PackedChunkPackMixin {
	@Shadow
	private int threshold;
	@Shadow
	private Deflater deflater;

	@WrapMethod(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;Lio/netty/buffer/ByteBuf;)V")
	private void afterburner$packOnce(ChannelHandlerContext ctx, ByteBuf uncompressed, ByteBuf out, Operation<Void> original) {
		if (MixinFailures.failed(Features.SHARED_CHUNK_COMPRESSION)) { original.call(ctx, uncompressed, out); return; }
		if (ChunkLink.isFrame(uncompressed)) {
			original.call(ctx, uncompressed, out);
			return;
		}
		if (SlowLinks.slow(ctx.channel())) {
			original.call(ctx, uncompressed, out);
			return;
		}
		PackedChunks.Packable packet = PackedChunks.writtenTo(uncompressed);
		if (packet == null || uncompressed.readableBytes() < threshold) {
			original.call(ctx, uncompressed, out);
			return;
		}
		PackedChunks.pack(packet, threshold, uncompressed, out, () -> original.call(ctx, uncompressed, out),
				(in, ref) -> NaDeflate.vanilla(deflater, in, ref));
	}
}
