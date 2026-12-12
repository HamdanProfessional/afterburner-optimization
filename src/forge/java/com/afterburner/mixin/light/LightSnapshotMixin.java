package com.afterburner.mixin.light;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.light.LightSnapshots;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LayerLightSectionStorage.class)
public abstract class LightSnapshotMixin<M extends DataLayerStorageMap<M>> {
	@Shadow
	@Final
	protected LongSet changedSections;

	@Unique
	private final LightSnapshots afterburner$snapshots = new LightSnapshots();

	@WrapOperation(method = "swapSectionMap", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/lighting/DataLayerStorageMap;copy()Lnet/minecraft/world/level/lighting/DataLayerStorageMap;"))
	private DataLayerStorageMap<?> afterburner$snapshot(DataLayerStorageMap<?> updating, Operation<DataLayerStorageMap<?>> original) {
		if (MixinFailures.failed(Features.LIGHT_SNAPSHOTS)) return original.call(updating);
		boolean overlay = afterburner$snapshots.prepare(((DataLayerMapAccessor) updating).afterburner$map(), changedSections);
		try {
			DataLayerStorageMap<?> copy = original.call(updating);
			if (!overlay) afterburner$snapshots.copied(((DataLayerMapAccessor) copy).afterburner$map());
			return copy;
		} finally {
			LightSnapshots.clearPending();
		}
	}
}
