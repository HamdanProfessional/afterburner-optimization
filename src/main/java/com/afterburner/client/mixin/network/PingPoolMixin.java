package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.ServerListSpeed;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.ThreadPoolExecutor;

@Mixin(ServerSelectionList.class)
public abstract class PingPoolMixin {
	@Shadow
	private static ThreadPoolExecutor THREAD_POOL;

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void afterburner$moreThreads(CallbackInfo ci) {
		if (MixinFailures.failed(Features.SERVER_LIST_SPEED)) return;
		if (THREAD_POOL.getCorePoolSize() < ServerListSpeed.THREADS) THREAD_POOL.setCorePoolSize(ServerListSpeed.THREADS);
	}
}
