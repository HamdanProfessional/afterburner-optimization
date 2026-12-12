package com.afterburner.mixin.light;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.light.UniformLight;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(SerializableChunkData.class)
public abstract class UniformLightLoadMixin {
	@org.spongepowered.asm.mixin.Unique
	private static final String SECTION = "Lnet/minecraft/world/level/chunk/storage/SerializableChunkData$SectionData;<init>(ILnet/minecraft/world/level/chunk/LevelChunkSection;Lnet/minecraft/world/level/chunk/DataLayer;Lnet/minecraft/world/level/chunk/DataLayer;)V";

	@ModifyArg(method = "parse", at = @At(value = "INVOKE", target = SECTION), index = 2)
	private static DataLayer afterburner$blockLight(DataLayer layer) {
		return MixinFailures.failed(Features.UNIFORM_LIGHT) ? layer : UniformLight.compact(layer);
	}

	@ModifyArg(method = "parse", at = @At(value = "INVOKE", target = SECTION), index = 3)
	private static DataLayer afterburner$skyLight(DataLayer layer) {
		return MixinFailures.failed(Features.UNIFORM_LIGHT) ? layer : UniformLight.compact(layer);
	}
}
