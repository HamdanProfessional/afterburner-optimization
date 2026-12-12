package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;

public final class LegacyTailHooks2 {
    private LegacyTailHooks2() {
    }

    public static boolean isFuel(final ItemStack stack) {
        return !stack.isEmpty() && stack.has(DataComponents.COOKING_FUEL);
    }

    public static boolean placeFood(final CampfireBlockEntity campfire, final LivingEntity entity, final ItemStack stack,
            final int cookTime) {
        return campfire.getLevel() instanceof ServerLevel level && campfire.placeFood(level, entity, stack);
    }

    public static Optional<RecipeHolder<CampfireCookingRecipe>> getCookableRecipe(final CampfireBlockEntity campfire,
            final ItemStack stack) {
        if (!(campfire.getLevel() instanceof ServerLevel level) || campfire.getItems().stream().noneMatch(ItemStack::isEmpty)) {
            return Optional.empty();
        }
        return level.recipeAccess().getRecipeFor(RecipeType.CAMPFIRE_COOKING, new SingleRecipeInput(stack), level);
    }

    public static Component getMessage(final SignText text, final int line, final boolean filtered) {
        return text.getMessages(filtered).get(line);
    }

    public static boolean isFacingFrontText(final SignBlockEntity sign, final Player player) {
        return sign.getSlotPlayerIsFacing(player) == SignTextSlot.FRONT;
    }

    public static BlockPredicate matchesBlocks(final Vec3i offset, final Block[] blocks) {
        return BlockPredicate.matchesBlocks(offset, List.of(blocks));
    }

    public static BlockPredicate matchesBlocks(final List<Block> blocks) {
        return BlockPredicate.matchesBlocks(blocks.toArray(new Block[0]));
    }

    public static net.minecraft.world.level.block.state.BlockState newBlockState(final Block block,
            final it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap<net.minecraft.world.level.block.state.properties.Property<?>, Comparable<?>> values,
            final com.mojang.serialization.MapCodec<net.minecraft.world.level.block.state.BlockState> codec) {
        final int size = values == null ? 0 : values.size();
        final net.minecraft.world.level.block.state.properties.Property<?>[] properties = new net.minecraft.world.level.block.state.properties.Property<?>[size];
        final Comparable<?>[] comparables = new Comparable<?>[size];
        if (values != null) {
            int i = 0;
            for (final var entry : values.reference2ObjectEntrySet()) {
                properties[i] = entry.getKey();
                comparables[i++] = entry.getValue();
            }
        }
        return new net.minecraft.world.level.block.state.BlockState(block, properties, comparables);
    }

    public static net.minecraft.core.particles.BlockParticleOption particleWithPos(
            final net.minecraft.core.particles.BlockParticleOption option, final net.minecraft.core.BlockPos pos) {
        return option;
    }

    public static net.minecraft.world.entity.vehicle.minecart.Minecart newMinecart(final net.minecraft.world.level.Level level, final double x, final double y, final double z) {
        return placed(new net.minecraft.world.entity.vehicle.minecart.Minecart(net.minecraft.world.entity.EntityTypes.MINECART, level), x, y, z);
    }

    public static net.minecraft.world.entity.vehicle.minecart.MinecartChest newChestMinecart(final net.minecraft.world.level.Level level, final double x, final double y,
            final double z) {
        return placed(new net.minecraft.world.entity.vehicle.minecart.MinecartChest(net.minecraft.world.entity.EntityTypes.CHEST_MINECART, level), x, y, z);
    }

    public static net.minecraft.world.entity.vehicle.minecart.MinecartFurnace newFurnaceMinecart(final net.minecraft.world.level.Level level, final double x, final double y,
            final double z) {
        return placed(new net.minecraft.world.entity.vehicle.minecart.MinecartFurnace(net.minecraft.world.entity.EntityTypes.FURNACE_MINECART, level), x, y, z);
    }

    private static <T extends net.minecraft.world.entity.vehicle.minecart.AbstractMinecart> T placed(final T cart, final double x, final double y, final double z) {
        cart.setPos(x, y, z);
        cart.setOldPosAndRot();
        return cart;
    }

    public static double furnaceXPush(final net.minecraft.world.entity.vehicle.minecart.MinecartFurnace cart) {
        return cart.push.x;
    }

    public static void setFurnaceXPush(final net.minecraft.world.entity.vehicle.minecart.MinecartFurnace cart, final double value) {
        cart.push = new net.minecraft.world.phys.Vec3(value, cart.push.y, cart.push.z);
    }

    public static double furnaceZPush(final net.minecraft.world.entity.vehicle.minecart.MinecartFurnace cart) {
        return cart.push.z;
    }

    public static void setFurnaceZPush(final net.minecraft.world.entity.vehicle.minecart.MinecartFurnace cart, final double value) {
        cart.push = new net.minecraft.world.phys.Vec3(cart.push.x, cart.push.y, value);
    }

    public static float dayTimePerTick(final net.minecraft.world.level.Level level) {
        return -1.0F;
    }

    public static float dayTimeFraction(final net.minecraft.world.level.Level level) {
        return 0.0F;
    }

    public static void setDayTimePerTick(final net.minecraft.world.level.Level level, final float perTick) {
    }

    public static void setDayTimeFraction(final net.minecraft.world.level.Level level, final float fraction) {
    }
}
