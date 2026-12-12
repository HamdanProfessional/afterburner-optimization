package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;

public class LegacySwordItem extends LegacyTieredItem {
    public LegacySwordItem(final LegacyTier tier, final Item.Properties properties) {
        super(tier, swordProperties(tier, properties));
    }

    private static Item.Properties swordProperties(final LegacyTier tier, final Item.Properties properties) {
        return properties.component(DataComponents.TOOL, LegacyTier.swordTool(tier))
                .component(DataComponents.WEAPON, new Weapon(1));
    }

    public static ItemAttributeModifiers createAttributes(final LegacyTier tier, final int attackDamage,
            final float attackSpeed) {
        return ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID,
                        attackDamage + tier.getAttackDamageBonus(), AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, attackSpeed,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build();
    }

    public boolean canAttackBlock(final BlockState state, final Level level, final BlockPos pos, final Player player) {
        return !player.isCreative();
    }
}
