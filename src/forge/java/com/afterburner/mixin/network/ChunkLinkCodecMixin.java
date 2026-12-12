package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.Platform;
import com.afterburner.network.ChunkLink;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ForgeHooks.class)
public abstract class ChunkLinkCodecMixin {
	@SuppressWarnings("rawtypes")
	@Inject(method = "getCustomPayloadCodec", at = @At("HEAD"), cancellable = true, remap = false)
	private static void afterburner$message(ResourceLocation id, int max, CallbackInfoReturnable<StreamCodec> cir) {
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		if (ChunkLink.isMessage(id) || ChunkLink.isIncoming(id) && Platform.isClient()) cir.setReturnValue(ChunkLink.codec(id));
	}
}
