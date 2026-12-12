package com.afterburner.mixin.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.worldgen.BiomeArea;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(ChunkGenerator.class)
public abstract class WgBiomeAreaDecorationMixin {
	@Inject(method = "applyBiomeDecoration", at = @At(value = "INVOKE", target = "Ljava/util/Set;retainAll(Ljava/util/Collection;)Z"))
	private void afterburner$area(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager, CallbackInfo ci,
			@Local(name = "possibleBiomes") Set<Holder<Biome>> possibleBiomes) {
		if (level instanceof BiomeArea.Region region && !MixinFailures.failed(Features.BIOME_FILTER_SKIP)) {
			region.afterburner$setBiomeArea(BiomeArea.of((ChunkGenerator) (Object) this, chunk.getPos(), possibleBiomes));
		}
	}

	@Inject(method = "applyBiomeDecoration", at = @At("TAIL"))
	private void afterburner$areaDone(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager, CallbackInfo ci) {
		if (level instanceof BiomeArea.Region region) region.afterburner$setBiomeArea(null);
	}
}
