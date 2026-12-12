package com.afterburner.mixin.network;

import com.afterburner.network.PackedChunks;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({ClientboundMoveEntityPacket.class, ClientboundRotateHeadPacket.class, ClientboundSetEntityMotionPacket.class,
		ClientboundSetEntityDataPacket.class, ClientboundSetEquipmentPacket.class, ClientboundUpdateAttributesPacket.class,
		ClientboundEntityPositionSyncPacket.class, ClientboundTeleportEntityPacket.class, ClientboundEntityEventPacket.class,
		ClientboundAnimatePacket.class, ClientboundSetPassengersPacket.class})
public abstract class NbEntityPackableMixin implements PackedChunks.Packable {
	@Unique
	private volatile boolean afterburner$shared;
	@Unique
	private volatile PackedChunks.@Nullable Packed afterburner$packed;

	@Override
	public boolean afterburner$shared() {
		return afterburner$shared;
	}

	@Override
	public void afterburner$markShared() {
		afterburner$shared = true;
	}

	@Override
	public PackedChunks.@Nullable Packed afterburner$packed() {
		return afterburner$packed;
	}

	@Override
	public void afterburner$keepPacked(PackedChunks.Packed packed) {
		afterburner$packed = packed;
	}
}
