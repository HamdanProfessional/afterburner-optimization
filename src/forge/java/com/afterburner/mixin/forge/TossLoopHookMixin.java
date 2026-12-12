package com.afterburner.mixin.forge;

import com.afterburner.entity.TossDrop;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ForgeHooks.class, remap = false)
public abstract class TossLoopHookMixin {
	@WrapOperation(method = "onPlayerTossEvent(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;"),
			require = 1)
	private static ItemEntity afterburner$vanillaDrop(Player player, ItemStack stack, boolean randomly, Prediction prediction,
			Operation<ItemEntity> original) {
		return player instanceof TossDrop drop ? drop.afterburner$vanillaDrop(stack, randomly, prediction) : original.call(player, stack, randomly, prediction);
	}
}
