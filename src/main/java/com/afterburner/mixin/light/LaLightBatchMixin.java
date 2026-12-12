package com.afterburner.mixin.light;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.light.LightBatchSink;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LayerLightSectionStorage.class)
public abstract class LaLightBatchMixin {
	@Shadow
	@Final
	private LightLayer layer;
	@Shadow
	@Final
	protected LightChunkGetter chunkSource;

	@Unique
	private @Nullable LongArrayList afterburner$pending;

	@WrapOperation(method = "swapSectionMap", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/LightChunkGetter;onLightUpdate(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/SectionPos;)V"))
	private void afterburner$collect(LightChunkGetter getter, LightLayer lightLayer, SectionPos pos, Operation<Void> original) {
		if (getter instanceof LightBatchSink && !MixinFailures.failed(Features.FAST_LIGHT_QUEUE)) {
			if (afterburner$pending == null) afterburner$pending = new LongArrayList(64);
			afterburner$pending.add(pos.asLong());
		} else {
			original.call(getter, lightLayer, pos);
		}
	}

	@Inject(method = "swapSectionMap", at = @At("TAIL"))
	private void afterburner$flush(CallbackInfo ci) {
		LongArrayList pending = afterburner$pending;
		if (pending != null && !pending.isEmpty()) {
			long[] sections = pending.toLongArray();
			pending.clear();
			if (pending.elements().length > 4096) afterburner$pending = null;
			((LightBatchSink) chunkSource).afterburner$lightChanged(layer, sections);
		}
	}
}
