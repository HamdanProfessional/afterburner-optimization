package com.afterburner.mixin.ai;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.ai.PathDanger;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.CompletableFuture;

@Mixin(MinecraftServer.class)
public abstract class PathReloadMixin {
	@ModifyReturnValue(method = "reloadResources", at = @At("RETURN"))
	private CompletableFuture<Void> afterburner$tagsChanged(CompletableFuture<Void> reload) {
		if (MixinFailures.failed(Features.FAST_PATHFINDING)) return reload;
		return reload.whenComplete((v, e) -> PathDanger.tagsChanged());
	}
}
