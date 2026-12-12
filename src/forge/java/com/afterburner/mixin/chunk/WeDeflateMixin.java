package com.afterburner.mixin.chunk;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.chunk.RegionDeflate;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.BufferedOutputStream;
import java.io.OutputStream;

@Mixin(RegionFileVersion.class)
public abstract class WeDeflateMixin {
	@Shadow
	@Final
	private int id;

	@Inject(method = "wrap(Ljava/io/OutputStream;)Ljava/io/OutputStream;", at = @At("HEAD"), cancellable = true)
	private void afterburner$deflate(OutputStream out, CallbackInfoReturnable<OutputStream> cir) {
		if (this.id != 2 || MixinFailures.failed(Features.REGION_DEFLATE_REUSE)) return;
		cir.setReturnValue(new BufferedOutputStream(RegionDeflate.wrap(out, RegionDeflate.level(Features.FAST_REGION_DEFLATE.enabled()))));
	}
}
