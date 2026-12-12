package com.afterburner.client.mixin.network;

import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.network.PacketProcessor$ListenerAndPacket")
public interface RfPacketEntryAccessor {
	@Accessor("packet")
	Packet<?> afterburner$packet();
}
