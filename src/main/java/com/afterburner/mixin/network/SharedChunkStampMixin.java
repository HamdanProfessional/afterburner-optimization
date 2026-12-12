package com.afterburner.mixin.network;

import com.afterburner.network.ChunkPackets;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Chunk.class)
public abstract class SharedChunkStampMixin implements ChunkPackets.Shared {
	@Shadow
	private boolean dirty;

	@Unique
	private long ab$stamp;
	@Unique
	private SPacketChunkData ab$packet;
	@Unique
	private long ab$packetStamp;
	@Unique
	private int ab$packetTick;

	@Redirect(method = {"generateHeightMap", "generateSkylightMap", "updateSkylightNeighborHeight", "relightBlock", "setBlockState", "setLightFor", "markDirty",
			"setModified"}, at = @At(value = "FIELD", target = "Lnet/minecraft/world/chunk/Chunk;dirty:Z", opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
	private void ab$marked(Chunk self, boolean value) {
		dirty = value;
		if (value) ab$stamp++;
	}

	@Inject(method = "setBiomeArray", at = @At("HEAD"))
	private void ab$biomes(byte[] biomes, CallbackInfo ci) {
		ab$stamp++;
	}

	@Override
	public long ab$stamp() {
		return ab$stamp;
	}

	@Override
	public SPacketChunkData ab$packet() {
		return ab$packet;
	}

	@Override
	public long ab$packetStamp() {
		return ab$packetStamp;
	}

	@Override
	public int ab$packetTick() {
		return ab$packetTick;
	}

	@Override
	public void ab$keep(SPacketChunkData packet, long stamp, int tick) {
		ab$packet = packet;
		ab$packetStamp = stamp;
		ab$packetTick = tick;
	}
}
