package com.afterburner.mixin.network;

import com.afterburner.network.ArrivalStamp;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ServerboundKeepAlivePacket.class)
public abstract class KeepAlivePacketMixin implements ArrivalStamp {
	@Unique
	private final long afterburner$arrived = Util.getMillis();

	@Override
	public long afterburner$arrived() {
		return this.afterburner$arrived;
	}
}
