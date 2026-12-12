package com.afterburner.mixin.network;

import com.afterburner.network.PackedPackets;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.network.play.server.SPacketMultiBlockChange;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({SPacketChunkData.class, SPacketMultiBlockChange.class, SPacketUpdateTileEntity.class})
public abstract class PackedPacketMixin implements PackedPackets.Packable {
	@Unique
	private volatile boolean ab$shared;
	@Unique
	private volatile PackedPackets.Packed ab$packed;

	@Override
	public boolean ab$shared() {
		return ab$shared;
	}

	@Override
	public void ab$markShared() {
		ab$shared = true;
	}

	@Override
	public PackedPackets.Packed ab$packed() {
		return ab$packed;
	}

	@Override
	public void ab$setPacked(PackedPackets.Packed packed) {
		ab$packed = packed;
	}
}
