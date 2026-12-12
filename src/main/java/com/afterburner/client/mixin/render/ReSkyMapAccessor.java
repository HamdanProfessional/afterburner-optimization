package com.afterburner.client.mixin.render;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.level.lighting.SkyLightSectionStorage$SkyDataLayerStorageMap")
public interface ReSkyMapAccessor {
	@Accessor("topSections")
	Long2IntOpenHashMap afterburner$topSections();

	@Accessor("currentLowestY")
	int afterburner$lowestY();
}
