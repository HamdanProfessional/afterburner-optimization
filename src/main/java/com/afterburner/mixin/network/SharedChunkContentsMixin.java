package com.afterburner.mixin.network;

import com.afterburner.network.ChunkPackets;
import java.util.List;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(SPacketChunkData.class)
public abstract class SharedChunkContentsMixin implements ChunkPackets.Contents {
	@Shadow
	private byte[] buffer;
	@Shadow
	private List<NBTTagCompound> tileEntityTags;

	@Override
	public byte[] ab$buffer() {
		return buffer;
	}

	@Override
	public List<NBTTagCompound> ab$blockEntities() {
		return tileEntityTags;
	}
}
