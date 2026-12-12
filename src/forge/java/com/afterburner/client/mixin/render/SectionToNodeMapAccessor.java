package com.afterburner.client.mixin.render;

import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SectionOcclusionGraph.SectionToNodeMap.class)
public interface SectionToNodeMapAccessor {
	@Accessor("nodes")
	SectionOcclusionGraph.Node[] afterburner$nodes();
}
