package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.LegacyBoatItem;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BoatItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BoatItem.class)
abstract class LegacyBoatItemMixin {
    @ModifyExpressionValue(method = "getBoat", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/item/BoatItem;entityType:Lnet/minecraft/world/entity/EntityType;"))
    private EntityType<?> afterburnerLoader$legacyType(final EntityType<?> type) {
        if ((Object) this instanceof LegacyBoatItem legacy) {
            final EntityType<?> own = legacy.legacyEntityType();
            if (own != null) {
                return own;
            }
        }
        return type;
    }
}
