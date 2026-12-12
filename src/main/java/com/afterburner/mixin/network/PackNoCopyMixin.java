package com.afterburner.mixin.network;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import java.util.zip.Deflater;
import net.minecraft.network.NettyCompressionEncoder;
import net.minecraft.network.PacketBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NettyCompressionEncoder.class)
public abstract class PackNoCopyMixin {
	@Unique
	private static final int AB$KEEP = 1 << 20;
	@Unique
	private static final ThreadLocal<byte[]> AB$SCRATCH = new ThreadLocal<>();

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
	private void ab$noCopy(ChannelHandlerContext ctx, ByteBuf in, ByteBuf out, CallbackInfo ci) {
		int size = in.readableBytes();
		if (size < threshold) return;
		PacketBuffer packet = new PacketBuffer(out);
		packet.writeVarInt(size);
		if (in.hasArray()) {
			deflater.setInput(in.array(), in.arrayOffset() + in.readerIndex(), size);
		} else {
			byte[] scratch = AB$SCRATCH.get();
			if (scratch == null || scratch.length < size) {
				scratch = new byte[size];
				if (size <= AB$KEEP) AB$SCRATCH.set(scratch);
			}
			in.getBytes(in.readerIndex(), scratch, 0, size);
			deflater.setInput(scratch, 0, size);
		}
		deflater.finish();
		while (!deflater.finished()) {
			int n = deflater.deflate(buffer);
			packet.writeBytes(buffer, 0, n);
		}
		deflater.reset();
		in.skipBytes(size);
		ci.cancel();
	}
}
