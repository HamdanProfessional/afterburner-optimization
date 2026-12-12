package com.afterburner.loader.content.item;

import com.afterburner.loader.content.ItemSlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Supplier;

public class SlotBucketItem extends BucketItem implements SlotItemAccess {
    private final ItemSlot slot;

    public SlotBucketItem(final ItemSlot slot, final Supplier<? extends Fluid> fluid, final Properties properties) {
        super(fluid, properties);
        this.slot = slot;
    }

    @Override
    public ItemSlot slot() {
        return slot;
    }

    @Override
    public DataComponentMap components() {
        return slot.components();
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final InteractionResult result = ItemLogic.use(slot, level, player, hand);
        return result != null ? result : super.use(level, player, hand);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final InteractionResult result = ItemLogic.useOn(slot, context);
        return result != null ? result : super.useOn(context);
    }

    @Override
    public void hurtEnemy(final ItemStack itemStack, final LivingEntity mob, final LivingEntity attacker) {
        super.hurtEnemy(itemStack, mob, attacker);
        ItemLogic.hurtEnemy(slot, itemStack, mob, attacker);
    }

    @Override
    public InteractionResult interactLivingEntity(final ItemStack itemStack, final Player player, final LivingEntity target,
                                                  final InteractionHand type) {
        final InteractionResult result = ItemLogic.interact(slot, itemStack, player, target, type);
        return result != null ? result : super.interactLivingEntity(itemStack, player, target, type);
    }

    @Override
    public boolean mineBlock(final ItemStack itemStack, final Level level, final BlockState state, final BlockPos pos,
                             final LivingEntity owner) {
        final boolean result = super.mineBlock(itemStack, level, state, pos, owner);
        ItemLogic.mined(slot, itemStack, level, state, pos, owner);
        return result;
    }

    @Override
    public void inventoryTick(final ItemStack itemStack, final ServerLevel level, final Entity owner,
                              final @Nullable EquipmentSlot equipmentSlot) {
        super.inventoryTick(itemStack, level, owner, equipmentSlot);
        ItemLogic.inventoryTick(slot, itemStack, level, owner, equipmentSlot);
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack itemStack, final Level level, final LivingEntity entity) {
        return ItemLogic.finishUsing(slot, super.finishUsingItem(itemStack, level, entity), level, entity);
    }

    @Override
    public boolean releaseUsing(final ItemStack itemStack, final Level level, final LivingEntity entity,
                                final int remainingTime) {
        final int used = getUseDuration(itemStack, entity) - remainingTime;
        return ItemLogic.release(slot, itemStack, level, entity, used) || super.releaseUsing(itemStack, level, entity, remainingTime);
    }

    @Override
    public void onCraftedBy(final ItemStack itemStack, final Player player) {
        super.onCraftedBy(itemStack, player);
        ItemLogic.crafted(slot, itemStack, player);
    }

    @Override
    public void appendHoverText(final ItemStack itemStack, final TooltipContext context, final TooltipDisplay display,
                                final Consumer<Component> builder, final TooltipFlag tooltipFlag) {
        super.appendHoverText(itemStack, context, display, builder, tooltipFlag);
        ItemLogic.tooltip(slot, itemStack, builder);
    }

    @Override
    public boolean isFoil(final ItemStack itemStack) {
        final Boolean foil = ItemLogic.foil(slot, itemStack);
        return foil != null ? foil : super.isFoil(itemStack);
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack itemStack) {
        final ItemUseAnimation animation = ItemLogic.useAnimation(slot);
        return animation != null ? animation : super.getUseAnimation(itemStack);
    }

    @Override
    public int getUseDuration(final ItemStack itemStack, final LivingEntity user) {
        return ItemLogic.hasCustomUse(slot) ? ItemLogic.useDuration(slot) : super.getUseDuration(itemStack, user);
    }

    @Override
    public int getBurnTime(final ItemStack itemStack, final @Nullable RecipeType<?> recipeType) {
        return ItemLogic.burnTime(slot);
    }

    @Override
    public ItemStackTemplate getCraftingRemainder(final ItemStack itemStack) {
        final ItemStackTemplate remainder = ItemLogic.craftingRemainder(slot);
        return remainder != null ? remainder : super.getCraftingRemainder(itemStack);
    }
}
