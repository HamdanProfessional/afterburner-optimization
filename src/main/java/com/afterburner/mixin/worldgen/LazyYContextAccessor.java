package com.afterburner.mixin.worldgen;

import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MaterialRuleContext.LazyYCondition.class)
public interface LazyYContextAccessor {
	@Accessor("context")
	MaterialRuleContext afterburner$context();
}
