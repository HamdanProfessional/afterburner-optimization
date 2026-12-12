package com.afterburner.loader.content.item;

import com.afterburner.loader.api.content.ItemBehaviors;
import com.afterburner.loader.api.content.ItemSpec;
import com.afterburner.loader.content.ContentManager;
import com.afterburner.loader.content.HotCalls;
import com.afterburner.loader.content.ItemSlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class ItemLogic {
    private ItemLogic() {}

    public static boolean hasCustomUse(final ItemSlot slot) {
        final ItemSpec spec = slot.spec();
        return spec.useAnimation != null && spec.food == null;
    }

    public static @Nullable InteractionResult use(final ItemSlot slot, final Level level, final Player player,
                                                  final InteractionHand hand) {
        final ItemBehaviors.Use callback = slot.behaviors().onUse;
        if (callback != null) {
            try {
                final InteractionResult result = callback.use(level, player, hand);
                if (result != null && result != InteractionResult.PASS) {
                    return result;
                }
            } catch (final Throwable t) {
                HotCalls.report(slot, "onUse", t);
                return InteractionResult.FAIL;
            }
        }
        if (hasCustomUse(slot)) {
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }
        return null;
    }

    public static @Nullable InteractionResult useOn(final ItemSlot slot, final UseOnContext context) {
        final ItemBehaviors.UseOn callback = slot.behaviors().onUseOn;
        if (callback == null) {
            return null;
        }
        try {
            final InteractionResult result = callback.useOn(context);
            return result == null || result == InteractionResult.PASS ? null : result;
        } catch (final Throwable t) {
            HotCalls.report(slot, "onUseOn", t);
            return InteractionResult.FAIL;
        }
    }

    public static void hurtEnemy(final ItemSlot slot, final ItemStack stack, final LivingEntity target,
                                 final LivingEntity attacker) {
        final ItemSpec spec = slot.spec();
        if (spec.tool != null && !spec.tool.onHitEffects.isEmpty() && !attacker.level().isClientSide()) {
            for (final ItemSpec.EffectChance chance : spec.tool.onHitEffects) {
                if (attacker.getRandom().nextFloat() < chance.chance) {
                    final MobEffectInstance instance = ItemComponents.effectInstance(chance, ContentManager.get()::resolveId);
                    if (instance != null) {
                        target.addEffect(instance, attacker);
                    }
                }
            }
        }
        final ItemBehaviors.HitEntity callback = slot.behaviors().onHitEntity;
        if (callback != null) {
            try {
                callback.hit(stack, target, attacker);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onHitEntity", t);
            }
        }
    }

    public static @Nullable InteractionResult interact(final ItemSlot slot, final ItemStack stack, final Player player,
                                                       final LivingEntity target, final InteractionHand hand) {
        final ItemBehaviors.InteractEntity callback = slot.behaviors().onInteractEntity;
        if (callback == null) {
            return null;
        }
        try {
            final InteractionResult result = callback.interact(stack, player, target, hand);
            return result == null || result == InteractionResult.PASS ? null : result;
        } catch (final Throwable t) {
            HotCalls.report(slot, "onInteractEntity", t);
            return InteractionResult.FAIL;
        }
    }

    public static void mined(final ItemSlot slot, final ItemStack stack, final Level level, final BlockState state,
                             final BlockPos pos, final LivingEntity miner) {
        final ItemBehaviors.MineBlock callback = slot.behaviors().onMineBlock;
        if (callback != null) {
            try {
                callback.mined(stack, level, state, pos, miner);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onMineBlock", t);
            }
        }
    }

    public static void inventoryTick(final ItemSlot slot, final ItemStack stack, final ServerLevel level, final Entity owner,
                                     final @Nullable EquipmentSlot equipmentSlot) {
        final ItemSpec spec = slot.spec();
        if (spec.armor != null && !spec.armor.wornEffects.isEmpty() && owner instanceof LivingEntity living
                && equipmentSlot != null && equipmentSlot == ItemComponents.armorType(spec.armor.slot).getSlot()
                && living.tickCount % 20 == 0) {
            for (final ItemSpec.EffectChance chance : spec.armor.wornEffects) {
                if (chance.chance >= 1.0F || living.getRandom().nextFloat() < chance.chance) {
                    final MobEffectInstance instance = ItemComponents.effectInstance(chance, ContentManager.get()::resolveId);
                    if (instance != null) {
                        living.addEffect(instance);
                    }
                }
            }
        }
        final ItemBehaviors.InventoryTick callback = slot.behaviors().onInventoryTick;
        if (callback != null) {
            try {
                callback.tick(stack, level, owner, equipmentSlot);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onInventoryTick", t);
            }
        }
    }

    public static ItemStack finishUsing(final ItemSlot slot, final ItemStack result, final Level level,
                                        final LivingEntity user) {
        final ItemBehaviors.FinishUsing callback = slot.behaviors().onFinishUsing;
        if (callback == null) {
            return result;
        }
        try {
            final ItemStack replaced = callback.finish(result, level, user);
            return replaced != null ? replaced : result;
        } catch (final Throwable t) {
            HotCalls.report(slot, "onFinishUsing", t);
            return result;
        }
    }

    public static boolean release(final ItemSlot slot, final ItemStack stack, final Level level, final LivingEntity user,
                                  final int ticksUsed) {
        final ItemBehaviors.ReleaseUsing callback = slot.behaviors().onReleaseUsing;
        if (callback == null) {
            return false;
        }
        try {
            callback.release(stack, level, user, ticksUsed);
        } catch (final Throwable t) {
            HotCalls.report(slot, "onReleaseUsing", t);
        }
        return true;
    }

    public static void crafted(final ItemSlot slot, final ItemStack stack, final Player player) {
        final ItemBehaviors.Crafted callback = slot.behaviors().onCrafted;
        if (callback != null) {
            try {
                callback.crafted(stack, player);
            } catch (final Throwable t) {
                HotCalls.report(slot, "onCrafted", t);
            }
        }
    }

    public static void tooltip(final ItemSlot slot, final ItemStack stack, final Consumer<Component> builder) {
        final ItemBehaviors.Tooltip callback = slot.behaviors().tooltip;
        if (callback != null) {
            final List<Component> lines = new ArrayList<>();
            try {
                callback.append(stack, lines);
            } catch (final Throwable t) {
                HotCalls.report(slot, "tooltip", t);
            }
            lines.forEach(builder);
        }
    }

    public static @Nullable Boolean foil(final ItemSlot slot, final ItemStack stack) {
        final ItemBehaviors.Foil callback = slot.behaviors().foil;
        if (callback == null) {
            return null;
        }
        try {
            return callback.hasGlint(stack);
        } catch (final Throwable t) {
            HotCalls.report(slot, "foil", t);
            return null;
        }
    }

    public static @Nullable ItemUseAnimation useAnimation(final ItemSlot slot) {
        return hasCustomUse(slot) ? ItemComponents.useAnimation(slot.spec().useAnimation) : null;
    }

    public static int useDuration(final ItemSlot slot) {
        return slot.spec().useDuration > 0 ? slot.spec().useDuration : 72000;
    }

    public static int burnTime(final ItemSlot slot) {
        return slot.spec().burnTime > 0 ? slot.spec().burnTime : -1;
    }

    public static void registerEvents() {
        net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent.BUS.addListener(ItemLogic::fastFurnaceBurnTime);
    }

    private static void fastFurnaceBurnTime(final net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent event) {
        if (event.getItemStack().getItem() instanceof SlotItemAccess access && access.slot().spec().burnTime > 0
                && (event.getRecipeType() == net.minecraft.world.item.crafting.RecipeType.BLASTING
                || event.getRecipeType() == net.minecraft.world.item.crafting.RecipeType.SMOKING)
                && event.getBurnTime() == access.slot().spec().burnTime) {
            event.setBurnTime(Math.max(1, access.slot().spec().burnTime / 2));
        }
    }

    public static @Nullable ItemStackTemplate craftingRemainder(final ItemSlot slot) {
        final String remainder = slot.spec().craftingRemainder;
        if (remainder == null || remainder.isBlank()) {
            return null;
        }
        final Identifier id = ContentManager.get().resolveId(remainder);
        if (id == null) {
            return null;
        }
        final Item item = BuiltInRegistries.ITEM.getValue(id);
        return item == null || item == net.minecraft.world.item.Items.AIR ? null : new ItemStackTemplate(item);
    }
}
