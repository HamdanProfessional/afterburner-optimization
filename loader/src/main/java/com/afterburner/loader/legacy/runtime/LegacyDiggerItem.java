package com.afterburner.loader.legacy.runtime;

import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.Block;

public class LegacyDiggerItem extends LegacyTieredItem {
    protected LegacyDiggerItem(final LegacyTier tier, final TagKey<Block> mineable, final Item.Properties properties) {
        this(tier, mineable, properties, new Weapon(2));
    }

    protected LegacyDiggerItem(final LegacyTier tier, final TagKey<Block> mineable, final Item.Properties properties,
            final Weapon weapon) {
        super(tier, properties.component(DataComponents.TOOL, LegacyTier.tool(tier, mineable, 1, true))
                .component(DataComponents.WEAPON, weapon));
    }

    public static ItemAttributeModifiers createAttributes(final LegacyTier tier, final float attackDamage,
            final float attackSpeed) {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID,
                        attackDamage + tier.getAttackDamageBonus(), AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, attackSpeed,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build();
    }
}
