package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.LegacySpawnEggItem;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpawnEggItem.class)
abstract class LegacySpawnEggItemMixin {
    @Inject(method = "getType", at = @At("RETURN"), cancellable = true)
    private static void afterburnerLoader$legacyType(final ItemStack stack, final CallbackInfoReturnable<EntityType<?>> cir) {
        if (stack.getItem() instanceof LegacySpawnEggItem legacy) {
            final EntityType<?> type = legacy.legacy$getType(stack);
            if (type != null) {
                cir.setReturnValue(type);
            }
        }
    }
}
