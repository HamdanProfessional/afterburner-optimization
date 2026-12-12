package com.afterburner.loader.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.bus.CancellableEventBus;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;
import net.minecraftforge.eventbus.internal.Event;

import java.util.function.Consumer;
import java.util.function.Predicate;

public interface Interactions {
    void onBlockBreak(BlockBreak handler);

    void onBlockPlace(BlockPlace handler);

    void onUseBlock(UseBlock handler);

    void onUseItem(UseItem handler);

    void onUseEntity(UseEntity handler);

    void onAttack(Attack handler);

    void onHurt(Hurt handler);

    void onDeath(Death handler);

    void onChat(Chat handler);

    void onPlayerTick(Consumer<Player> handler);

    <E extends Event> void listen(EventBus<E> bus, Consumer<E> listener);

    <E extends Event & Cancellable> void listenCancellable(CancellableEventBus<E> bus, Predicate<E> listener);

    @FunctionalInterface
    interface BlockBreak {
        boolean allow(ServerPlayer player, Level level, BlockPos pos, BlockState state);
    }

    @FunctionalInterface
    interface BlockPlace {
        boolean allow(Entity entity, Level level, BlockPos pos, BlockState placed);
    }

    @FunctionalInterface
    interface UseBlock {
        InteractionResult use(Player player, InteractionHand hand, BlockPos pos, Direction face);
    }

    @FunctionalInterface
    interface UseItem {
        InteractionResult use(Player player, InteractionHand hand, ItemStack stack);
    }

    @FunctionalInterface
    interface UseEntity {
        InteractionResult use(Player player, InteractionHand hand, Entity target);
    }

    @FunctionalInterface
    interface Attack {
        boolean allow(Player player, Entity target);
    }

    @FunctionalInterface
    interface Hurt {
        float hurt(LivingEntity entity, DamageSource source, float amount);
    }

    @FunctionalInterface
    interface Death {
        boolean allow(LivingEntity entity, DamageSource source);
    }

    @FunctionalInterface
    interface Chat {
        Component chat(ServerPlayer player, Component message);
    }
}
