package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingBlockEntity;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.CompletableFuture;

@Mixin(MinecraftServer.class)
public abstract class SleepReloadMixin {
	@ModifyReturnValue(method = "reloadResources", at = @At("RETURN"))
	private CompletableFuture<Void> afterburner$wakeAll(CompletableFuture<Void> reload) {
		if (MixinFailures.failed(Features.IDLE_BLOCK_ENTITIES)) return reload;
		return reload.whenComplete((v, e) -> SleepingBlockEntity.EPOCH.incrementAndGet());
	}
}
