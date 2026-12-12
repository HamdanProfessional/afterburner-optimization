package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.ChunkLink;
import com.afterburner.network.PackedChunks;
import com.afterburner.network.SlowLinks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.CompressionEncoder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(CompressionEncoder.class)
public abstract class PackedChunkPackMixin {
	@Shadow
	private int threshold;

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
		int length = uncompressed.readableBytes();
		if (packet == null || length < threshold) {
			original.call(ctx, uncompressed, out);
			return;
		}
		long crc = PackedChunks.crc(uncompressed);
		PackedChunks.Packed packed = packet.afterburner$packed();
		if (packed != null && packed.threshold() == threshold && packed.length() == length && packed.crc() == crc) {
			uncompressed.skipBytes(length);
			out.writeBytes(packed.bytes());
			return;
		}
		int start = out.writerIndex();
		original.call(ctx, uncompressed, out);
		byte[] bytes = new byte[out.writerIndex() - start];
		out.getBytes(start, bytes);
		packet.afterburner$keepPacked(new PackedChunks.Packed(threshold, length, crc, bytes));
	}
}
