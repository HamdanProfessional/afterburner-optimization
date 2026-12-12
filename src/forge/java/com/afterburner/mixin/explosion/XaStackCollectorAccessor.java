package com.afterburner.mixin.explosion;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.level.ServerExplosion$StackCollector")
public interface XaStackCollectorAccessor {
	@Accessor("stack")
	ItemStack afterburner$stack();

	@Accessor("pos")
	BlockPos afterburner$pos();
}
