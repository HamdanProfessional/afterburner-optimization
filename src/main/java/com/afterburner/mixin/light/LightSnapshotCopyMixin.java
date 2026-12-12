package com.afterburner.mixin.light;

import com.afterburner.light.LightSnapshots;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.level.chunk.DataLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = {"net.minecraft.world.level.lighting.BlockLightSectionStorage$BlockDataLayerStorageMap",
		"net.minecraft.world.level.lighting.SkyLightSectionStorage$SkyDataLayerStorageMap"})
public abstract class LightSnapshotCopyMixin {
	@WrapOperation(method = "copy", at = @At(value = "INVOKE",
			target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;clone()Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;"))
	private Long2ObjectOpenHashMap<DataLayer> afterburner$overlay(Long2ObjectOpenHashMap<DataLayer> map, Operation<Long2ObjectOpenHashMap<DataLayer>> original) {
		Long2ObjectOpenHashMap<DataLayer> overlay = LightSnapshots.pending();
		return overlay != null ? overlay : original.call(map);
	}
}
