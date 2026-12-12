package com.afterburner.mixin.network;

import com.afterburner.network.PackedChunks;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({ClientboundLightUpdatePacket.class, ClientboundBlockEntityDataPacket.class, ClientboundSectionBlocksUpdatePacket.class})
public abstract class NaPackableMixin implements PackedChunks.Packable {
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
