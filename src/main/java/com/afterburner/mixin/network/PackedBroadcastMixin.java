package com.afterburner.mixin.network;

import com.afterburner.network.PackedPackets;
import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.Packet;
import net.minecraft.server.management.PlayerChunkMapEntry;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(PlayerChunkMapEntry.class)
public abstract class PackedBroadcastMixin {
	@Shadow
	@Final
	private List<EntityPlayerMP> players;

	@ModifyVariable(method = "sendPacket", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private Packet<?> ab$broadcast(Packet<?> packet) {
		if (players.size() > 1) PackedPackets.share(packet);
		return packet;
	}
}
