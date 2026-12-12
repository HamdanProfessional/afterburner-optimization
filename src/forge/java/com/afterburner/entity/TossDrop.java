package com.afterburner.entity;

import net.minecraft.util.Prediction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public interface TossDrop {
	@Nullable ItemEntity afterburner$vanillaDrop(ItemStack stack, boolean randomly, Prediction prediction);
}
