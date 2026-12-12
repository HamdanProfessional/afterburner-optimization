package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.Platform;
import com.afterburner.network.ChunkLink;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NetworkRegistry.class)
public abstract class ChunkLinkCodecMixin {
	@SuppressWarnings("rawtypes")
	@Inject(method = "getCodec", at = @At("HEAD"), cancellable = true, remap = false)
	private static void afterburner$message(ResourceLocation id, ConnectionProtocol protocol, PacketFlow flow, CallbackInfoReturnable<StreamCodec> cir) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		if (protocol != ConnectionProtocol.PLAY) return;
		if (flow == PacketFlow.SERVERBOUND) {
			if (ChunkLink.isMessage(id)) cir.setReturnValue(ChunkLink.codec(id));
			else if (ChunkLink.isHello(id)) cir.setReturnValue(DiscardedPayload.codec(id, 32767));
		} else if (ChunkLink.isIncoming(id) && Platform.isClient()) {
			cir.setReturnValue(ChunkLink.codec(id));
		}
	}
}
