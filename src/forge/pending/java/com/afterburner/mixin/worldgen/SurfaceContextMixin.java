package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.BiomeZoom;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MaterialRuleContext.class)
public abstract class SurfaceContextMixin implements BiomeZoom.Receiver {
	@Shadow
	private @Nullable Holder<Biome> biome;
	@Shadow
	private int blockX;
	@Shadow
	private int blockY;
	@Shadow
	private int blockZ;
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

	@Inject(method = "getBiome", at = @At("HEAD"), cancellable = true)
	private void afterburner$zoomed(CallbackInfoReturnable<Holder<Biome>> cir) {
		BiomeZoom zoom = this.afterburner$zoom;
		if (zoom == null || this.biome != null || MixinFailures.failed(Features.FAST_SURFACE)) return;
		Holder<Biome> found = zoom.get(this.blockX, this.blockY, this.blockZ);
		this.biome = found;
		cir.setReturnValue(found);
	}
}
