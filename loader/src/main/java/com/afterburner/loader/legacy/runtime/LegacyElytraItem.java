package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;

public class LegacyElytraItem extends Item {
    public LegacyElytraItem(final Item.Properties properties) {
        super(properties
                .component(DataComponents.GLIDER, Unit.INSTANCE)
                .component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.CHEST)
                        .setEquipSound(SoundEvents.ARMOR_EQUIP_ELYTRA)
                        .setAsset(EquipmentAssets.ELYTRA)
                        .build())
                .repairable(Items.PHANTOM_MEMBRANE));
    }

    public static boolean isFlyEnabled(final ItemStack stack) {
        return stack.getDamageValue() < stack.getMaxDamage() - 1;
    }

    public boolean isValidRepairItem(final ItemStack stack, final ItemStack repair) {
        return repair.is(Items.PHANTOM_MEMBRANE);
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack held = player.getItemInHand(hand);
        final Equippable equippable = held.get(DataComponents.EQUIPPABLE);
        return equippable == null ? InteractionResult.PASS : equippable.swapWithEquipmentSlot(held, player);
    }

    public Holder<SoundEvent> getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_ELYTRA;
    }

    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.CHEST;
    }
}
