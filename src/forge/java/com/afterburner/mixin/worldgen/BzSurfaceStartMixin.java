package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.BiomeZoom;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SurfaceSystem.class)
public abstract class BzSurfaceStartMixin {
	@WrapOperation(method = "buildSurface", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/BiomeManager;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
	private Holder<Biome> afterburner$zoomedStart(BiomeManager manager, BlockPos pos, Operation<Holder<Biome>> original, @Local SurfaceRules.Context context) {
		if (MixinFailures.failed(Features.FAST_SURFACE) || MixinFailures.failed(Features.BIOME_ZOOM_CACHE)) return original.call(manager, pos);
		BiomeZoom zoom = ((BiomeZoom.Receiver) (Object) context).afterburner$zoom();
		if (zoom == null) return original.call(manager, pos);
		return zoom.get(pos.getX(), pos.getY(), pos.getZ());
	}
}
