package com.afterburner.mixin.network;

import com.afterburner.network.PackedPackets;
import net.minecraft.network.NettyPacketEncoder;
import net.minecraft.network.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(NettyPacketEncoder.class)
public abstract class PackedEncodeMixin {
	@ModifyVariable(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/Packet;Lio/netty/buffer/ByteBuf;)V", at = @At("HEAD"),
			argsOnly = true, ordinal = 0, require = 0)
	private Packet<?> ab$encoding(Packet<?> packet) {
		PackedPackets.encoding(packet);
		return packet;
	}
}
