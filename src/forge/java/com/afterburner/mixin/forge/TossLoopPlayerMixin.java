package com.afterburner.mixin.forge;

import com.afterburner.entity.TossDrop;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Player.class)
public abstract class TossLoopPlayerMixin extends Avatar implements TossDrop {
	protected TossLoopPlayerMixin(EntityType<? extends LivingEntity> type, Level level) {
		super(type, level);
	}

	@Override
	public @Nullable ItemEntity afterburner$vanillaDrop(ItemStack stack, boolean randomly, Prediction prediction) {
		return super.drop(stack, randomly, prediction);
	}
}
