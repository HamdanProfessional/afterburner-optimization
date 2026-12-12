package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.BiomeZoom;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Mixin(SurfaceRules.Context.class)
public abstract class SurfaceContextMixin implements BiomeZoom.Receiver {
	@Shadow
	Supplier<Holder<Biome>> biome;
	@Unique
	private @Nullable BiomeZoom afterburner$zoom;

	@Override
	public void afterburner$setBiomeManager(BiomeManager manager) {
		this.afterburner$zoom = new BiomeZoom(manager);
	}

	@Override
	public @Nullable BiomeZoom afterburner$zoom() {
		return this.afterburner$zoom;
	}

	@Inject(method = "updateY", at = @At("TAIL"))
	private void afterburner$zoomed(int stoneDepthAbove, int stoneDepthBelow, int waterHeight, int blockX, int blockY, int blockZ, CallbackInfo ci) {
		BiomeZoom zoom = this.afterburner$zoom;
		if (zoom == null || MixinFailures.failed(Features.FAST_SURFACE)) return;
		this.biome = zoom.supplierAt(blockX, blockY, blockZ);
	}
}
