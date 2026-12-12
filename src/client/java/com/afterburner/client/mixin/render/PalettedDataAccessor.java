package com.afterburner.client.mixin.render;

import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PalettedContainer.class)
public interface PalettedDataAccessor {
	@Accessor("data")
	PalettedContainer.Data<?> afterburner$data();
}
