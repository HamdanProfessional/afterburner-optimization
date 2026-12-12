package com.afterburner.loader.mixin;

import com.afterburner.loader.forge.LiveDataFilter;
import java.io.InputStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PathPackResources.class)
abstract class PathPackResourcesMixin {
    @Inject(method = "getResource(Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/Identifier;)"
            + "Lnet/minecraft/server/packs/resources/IoSupplier;", at = @At("HEAD"), cancellable = true)
    private void afterburnerLoader$hide(final PackType type, final Identifier id,
            final CallbackInfoReturnable<IoSupplier<InputStream>> callback) {
        if (LiveDataFilter.hides(((PackResources) (Object) this).packId(), type, id)) {
            callback.setReturnValue(null);
        }
    }

    @Inject(method = "listResources(Lnet/minecraft/server/packs/PackType;Ljava/lang/String;Ljava/lang/String;"
            + "Lnet/minecraft/server/packs/PackResources$ResourceOutput;)V", at = @At("HEAD"), cancellable = true)
    private void afterburnerLoader$hideListed(final PackType type, final String namespace, final String path,
            final PackResources.ResourceOutput output, final CallbackInfo callback) {
        final PackResources self = (PackResources) (Object) this;
        if (output instanceof LiveDataFilter.Filtered || !LiveDataFilter.filters(self.packId(), type)) {
            return;
        }
        callback.cancel();
        self.listResources(type, namespace, path, new LiveDataFilter.Filtered(self.packId(), output));
    }
}
