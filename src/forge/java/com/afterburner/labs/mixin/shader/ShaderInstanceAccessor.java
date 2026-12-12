package com.afterburner.labs.mixin.shader;

import com.mojang.blaze3d.shaders.Uniform;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShaderInstance.class)
public interface ShaderInstanceAccessor {
	@Accessor("lastProgramId")
	static void afterburner$setLastProgramId(int id) {
		throw new AssertionError();
	}

	@Accessor("samplerNames")
	List<String> afterburner$samplerNames();

	@Accessor("uniforms")
	List<Uniform> afterburner$uniforms();
}
