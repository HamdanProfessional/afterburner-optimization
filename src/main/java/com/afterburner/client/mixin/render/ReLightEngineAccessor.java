package com.afterburner.client.mixin.render;

import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelLightEngine.class)
public interface ReLightEngineAccessor {
	@Accessor("blockEngine")
	@Nullable LightEngine<?, ?> afterburner$blockEngine();

	@Accessor("skyEngine")
	@Nullable LightEngine<?, ?> afterburner$skyEngine();
}
