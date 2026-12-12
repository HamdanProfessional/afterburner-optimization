package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.Holder;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.ArmorType;

public class LegacyArmorItem extends Item implements LegacyEquipable {
    public static final DispenseItemBehavior DISPENSE_ITEM_BEHAVIOR = new DefaultDispenseItemBehavior();

    protected final ArmorType type;
    protected final Holder<LegacyArmorMaterial> material;

    public LegacyArmorItem(final Holder<LegacyArmorMaterial> material, final ArmorType type, final Item.Properties properties) {
        super(LegacyArmorMaterial.armorProperties(material, type, properties));
        this.material = material;
        this.type = type;
    }

    public static boolean dispenseArmor(final BlockSource source, final ItemStack stack) {
        return false;
    }

    public ArmorType getType() {
        return type;
    }

    public int getEnchantmentValue() {
        return material.value().enchantmentValue();
    }

    public Holder<LegacyArmorMaterial> getMaterial() {
        return material;
    }

    public boolean isValidRepairItem(final ItemStack toRepair, final ItemStack repair) {
        try {
            return material.value().repairIngredient().get().test(repair);
        } catch (final RuntimeException e) {
            return false;
        }
    }

    public int getDefense() {
        return material.value().getDefense(type);
    }

    public float getToughness() {
        return material.value().toughness();
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return type.getSlot();
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return material.value().equipSound();
    }
}
