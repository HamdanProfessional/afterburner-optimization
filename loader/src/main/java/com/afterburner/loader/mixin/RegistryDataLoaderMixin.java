package com.afterburner.loader.mixin;

import com.afterburner.loader.forge.LiveDataErrors;
import java.util.Map;
import net.minecraft.ReportedException;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RegistryDataLoader.class)
abstract class RegistryDataLoaderMixin {
    @Inject(method = "logErrors", at = @At("HEAD"))
    private static void afterburnerLoader$tell(final Map<ResourceKey<?>, Exception> errors,
            final CallbackInfoReturnable<ReportedException> callback) {
        LiveDataErrors.record(errors);
        com.afterburner.loader.forge.WorldLoadRetry.record(errors);
    }
}
