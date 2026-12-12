package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.ChunkPackets;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class SharedChunkSweepMixin {
	@Shadow
	public abstract int getTickCount();

	@Shadow
	public abstract int getPlayerCount();

	@Inject(method = "tickServer", at = @At("TAIL"))
	private void afterburner$forgetOldPackets(BooleanSupplier haveTime, CallbackInfo ci) {
		if (MixinFailures.failed(Features.SHARED_CHUNK_PACKETS)) return;
		if (getTickCount() % 20 == 0) ChunkPackets.sweep(getTickCount(), getPlayerCount());
	}
}
