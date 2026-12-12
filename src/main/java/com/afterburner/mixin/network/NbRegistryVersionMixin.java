package com.afterburner.mixin.network;

import com.afterburner.network.RegistrySyncCache;
import net.minecraft.core.MappedRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MappedRegistry.class)
public abstract class NbRegistryVersionMixin {
	@Inject(method = {"bindTags", "resetTags"}, at = @At("HEAD"), require = 2)
	private void afterburner$tagsChange(CallbackInfo ci) {
		RegistrySyncCache.invalidate();
	}

	@Inject(method = "createTag", at = @At("HEAD"), require = 1)
	private void afterburner$tagAdded(CallbackInfoReturnable<?> cir) {
		RegistrySyncCache.invalidate();
	}

	@Inject(method = "register", at = @At("HEAD"), require = 1)
	private void afterburner$registryChange(CallbackInfoReturnable<?> cir) {
		RegistrySyncCache.invalidate();
	}
}
