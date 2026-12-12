package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;

public interface LegacyEquipable {
    EquipmentSlot getEquipmentSlot();

    default Holder<SoundEvent> getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_GENERIC;
    }

    default LegacyInteractionResultHolder<ItemStack> swapWithEquipmentSlot(final Item item, final Level level, final Player player,
            final InteractionHand hand) {
        final ItemStack held = player.getItemInHand(hand);
        final Equippable equippable = held.get(DataComponents.EQUIPPABLE);
        if (equippable == null) {
            return LegacyInteractionResultHolder.pass(held);
        }
        final InteractionResult result = equippable.swapWithEquipmentSlot(held, player);
        final ItemStack after = result instanceof InteractionResult.Success success && success.heldItemTransformedTo() != null
                ? success.heldItemTransformedTo() : held;
        return LegacyInteractionResultHolder.of(result, after);
    }

    static LegacyEquipable get(final ItemStack stack) {
        if (stack.getItem() instanceof LegacyEquipable equipable) {
            return equipable;
        }
        if (stack.getItem() instanceof BlockItem block && block.getBlock() instanceof LegacyEquipable equipable) {
            return equipable;
        }
        return null;
    }

    static Object made(final ResourceKey<?> key, final Object entry) {
        if (!(entry instanceof Item item) || entry instanceof LegacyArmorItem || !key.registryKey().equals(net.minecraft.core.registries.Registries.ITEM)) {
            return entry;
        }
        final LegacyEquipable equipable = item instanceof LegacyEquipable own ? own
                : item instanceof BlockItem block && block.getBlock() instanceof LegacyEquipable worn ? worn : null;
        if (equipable == null) {
            return entry;
        }
        @SuppressWarnings("unchecked")
        final ResourceKey<Item> itemKey = (ResourceKey<Item>) key;
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.add(itemKey, (components, lookup, id) -> {
            try {
                components.set(DataComponents.EQUIPPABLE,
                        Equippable.builder(equipable.getEquipmentSlot()).setEquipSound(equipable.getEquipSound()).build());
            } catch (final RuntimeException | LinkageError e) {
                LegacyEvents.LOGGER.warn("{} can't be worn on 26.3: {}", id.identifier(), e.toString());
            }
        });
        return entry;
    }
}
