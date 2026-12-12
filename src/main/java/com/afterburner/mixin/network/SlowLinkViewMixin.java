package com.afterburner.mixin.network;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.network.SlowLinks;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
public abstract class SlowLinkViewMixin {
	@ModifyReturnValue(method = "getPlayerViewDistance", at = @At("RETURN"))
	private int afterburner$slowLink(int distance, ServerPlayer player) {
		if (MixinFailures.failed(Features.SLOW_LINKS)) return distance;
		return SlowLinks.cap(player, distance);
	}
}
