package com.afterburner.client.mixin.render;

import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.renderer.SectionOcclusionGraph$GraphState")
public interface GraphStateAccessor {
	@Accessor("storage")
	SectionOcclusionGraph.GraphStorage afterburner$storage();
}
