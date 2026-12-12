package com.afterburner.mixin.spawn;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(targets = "net.minecraft.world.attribute.EnvironmentAttributeSystem$ValueSampler")
public interface AttributeSamplerAccessor {
	@Accessor("baseValue")
	Object afterburner$baseValue();

	@Accessor("layers")
	List<?> afterburner$layers();
}
