package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.LightResend;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

@Mixin(ChunkHolder.class)
public abstract class NlLightResendMixin implements LightResend.Kept {
	@Unique
	private volatile byte[][] afterburner$keptSky, afterburner$keptBlock;
	@Unique
	private boolean afterburner$allDropped;
	@Unique
	private ClientboundLightUpdatePacket afterburner$full;

	@Override
	public byte[][] afterburner$keptSky() {
		return this.afterburner$keptSky;
	}

	@Override
	public byte[][] afterburner$keptBlock() {
		return this.afterburner$keptBlock;
	}

	@Override
	public void afterburner$setKept(byte[][] sky, byte[][] block) {
		this.afterburner$keptSky = sky;
		this.afterburner$keptBlock = block;
	}

	@WrapOperation(method = "broadcastChanges", at = @At(value = "NEW",
			target = "(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/lighting/LevelLightEngine;Ljava/util/BitSet;Ljava/util/BitSet;)Lnet/minecraft/network/protocol/game/ClientboundLightUpdatePacket;"))
	private ClientboundLightUpdatePacket afterburner$filter(ChunkPos pos, LevelLightEngine engine, BitSet sky, BitSet block,
			Operation<ClientboundLightUpdatePacket> original) {
		this.afterburner$allDropped = false;
		this.afterburner$full = null;
		if (MixinFailures.failed(Features.LIGHT_RESEND) || sky == null || block == null) return original.call(pos, engine, sky, block);
		if (LightResend.CHECK) this.afterburner$full = original.call(pos, engine, (BitSet) sky.clone(), (BitSet) block.clone());
		if (LightResend.filter(this, pos, engine, sky, block)) {
			this.afterburner$allDropped = true;
			return null;
		}
		return original.call(pos, engine, sky, block);
	}

	@WrapOperation(method = "broadcastChanges", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/server/level/ChunkHolder;broadcast(Ljava/util/List;Lnet/minecraft/network/protocol/Packet;)V"))
	private void afterburner$send(ChunkHolder self, List<ServerPlayer> players, Packet<?> packet, Operation<Void> original) {
		if (LightResend.CHECK && (this.afterburner$full != null || packet == null)) {
			ClientboundLightUpdatePacket full = this.afterburner$full;
			this.afterburner$full = null;
			this.afterburner$allDropped = false;
			List<ServerPlayer> control = new ArrayList<>(), rest = new ArrayList<>();
			for (ServerPlayer player : players) (player.getGameProfile().getName().startsWith("NlCtl") ? control : rest).add(player);
			if (!control.isEmpty() && full != null) original.call(self, control, full);
			if (!rest.isEmpty() && packet != null) original.call(self, rest, packet);
			return;
		}
		if (this.afterburner$allDropped && packet == null) {
			this.afterburner$allDropped = false;
			return;
		}
		original.call(self, players, packet);
	}
}
