package com.afterburner.mixin.client;

import com.afterburner.client.BuildCache;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeColorHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BiomeColorHelper.class)
public abstract class BiomeBlendMixin {
	@Inject(method = "getGrassColorAtPos", at = @At("HEAD"), cancellable = true)
	private static void ab$grass(IBlockAccess view, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		ab$cached(view, pos, BuildCache.GRASS, cir);
	}

	@Inject(method = "getFoliageColorAtPos", at = @At("HEAD"), cancellable = true)
	private static void ab$foliage(IBlockAccess view, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		ab$cached(view, pos, BuildCache.FOLIAGE, cir);
	}

	@Inject(method = "getWaterColorAtPos", at = @At("HEAD"), cancellable = true)
	private static void ab$water(IBlockAccess view, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
		ab$cached(view, pos, BuildCache.WATER, cir);
	}

	@Unique
	private static void ab$cached(IBlockAccess view, BlockPos pos, int kind, CallbackInfoReturnable<Integer> cir) {
		BuildCache cache = BuildCache.of(view);
		if (cache == null) return;
		int colour = cache.blend(view, pos, kind);
		if (colour >= 0) cir.setReturnValue(colour);
	}
}
