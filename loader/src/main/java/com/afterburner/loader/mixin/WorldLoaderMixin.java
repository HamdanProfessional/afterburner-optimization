package com.afterburner.loader.mixin;

import com.afterburner.loader.forge.WorldLoadRetry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.WorldLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldLoader.class)
abstract class WorldLoaderMixin {
    @Inject(method = "load", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void afterburnerLoader$retry(final WorldLoader.InitConfig config, final WorldLoader.WorldDataSupplier supplier,
            final WorldLoader.ResultFactory factory, final Executor background, final Executor main,
            final CallbackInfoReturnable<CompletableFuture> callback) {
        if (!WorldLoadRetry.wanted()) {
            return;
        }
        callback.setReturnValue(WorldLoadRetry.load(config.packConfig().packRepository(),
                () -> WorldLoader.load(config, supplier, factory, background, main)));
    }
}
