package com.afterburner.loader.api.content;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public final class ItemBehaviors {
    public Use onUse;
    public UseOn onUseOn;
    public HitEntity onHitEntity;
    public InteractEntity onInteractEntity;
    public MineBlock onMineBlock;
    public InventoryTick onInventoryTick;
    public FinishUsing onFinishUsing;
    public ReleaseUsing onReleaseUsing;
    public Crafted onCrafted;
    public Tooltip tooltip;
    public Foil foil;

    public ItemBehaviors() {}

    @FunctionalInterface
    public interface Use {
        InteractionResult use(Level level, Player player, InteractionHand hand);
    }

    @FunctionalInterface
    public interface UseOn {
        InteractionResult useOn(UseOnContext context);
    }

    @FunctionalInterface
    public interface HitEntity {
        void hit(ItemStack stack, LivingEntity target, LivingEntity attacker);
    }

    @FunctionalInterface
    public interface InteractEntity {
        InteractionResult interact(ItemStack stack, Player player, LivingEntity target, InteractionHand hand);
    }

    @FunctionalInterface
    public interface MineBlock {
        void mined(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner);
    }

    @FunctionalInterface
    public interface InventoryTick {
        void tick(ItemStack stack, ServerLevel level, Entity owner, EquipmentSlot slot);
    }

    @FunctionalInterface
    public interface FinishUsing {
        ItemStack finish(ItemStack stack, Level level, LivingEntity user);
    }

    @FunctionalInterface
    public interface ReleaseUsing {
        void release(ItemStack stack, Level level, LivingEntity user, int ticksUsed);
    }

    @FunctionalInterface
    public interface Crafted {
        void crafted(ItemStack stack, Player player);
    }

    @FunctionalInterface
    public interface Tooltip {
        void append(ItemStack stack, List<Component> lines);
    }

    @FunctionalInterface
    public interface Foil {
        boolean hasGlint(ItemStack stack);
    }
}
