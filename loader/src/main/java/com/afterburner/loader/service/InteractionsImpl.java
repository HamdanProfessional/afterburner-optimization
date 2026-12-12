package com.afterburner.loader.service;

import com.afterburner.loader.api.Interactions;
import com.afterburner.loader.content.HotCalls;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.bus.CancellableEventBus;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;
import net.minecraftforge.eventbus.api.listener.EventListener;
import net.minecraftforge.eventbus.internal.Event;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class InteractionsImpl implements Interactions {
    private final String owner;
    private final Logger logger;
    private final boolean serverSide;
    private final List<Registration> registrations = new ArrayList<>();
    private volatile boolean disposed;

    private record Registration(EventBus<?> bus, EventListener listener) {}

    public InteractionsImpl(final String owner, final Logger logger, final boolean serverSide) {
        this.owner = owner;
        this.logger = logger;
        this.serverSide = serverSide;
    }

    private boolean onOwnSide(final LevelAccessor level) {
        return level != null && level.isClientSide() != serverSide;
    }

    private void report(final String hook, final Throwable t) {
        HotCalls.reportHook(owner, "interaction handler " + hook, t);
    }

    private synchronized void track(final EventBus<?> bus, final EventListener listener) {
        if (disposed) {
            bus.removeListener(listener);
            throw new IllegalStateException("Hot mod " + owner + " has been unloaded");
        }
        registrations.add(new Registration(bus, listener));
    }

    private static boolean cancels(final InteractionResult result) {
        return result != null && !(result instanceof InteractionResult.Pass);
    }

    @Override
    public void onBlockBreak(final BlockBreak handler) {
        Objects.requireNonNull(handler);
        track(BlockEvent.BreakEvent.BUS, BlockEvent.BreakEvent.BUS.addListener((Predicate<BlockEvent.BreakEvent>) event -> {
            if (!onOwnSide(event.getLevel()) || !(event.getPlayer() instanceof ServerPlayer player)
                    || !(event.getLevel() instanceof Level level)) {
                return false;
            }
            try {
                if (handler.allow(player, level, event.getPos(), event.getState())) {
                    return false;
                }
                event.setResult(Result.DENY);
                return true;
            } catch (final Throwable t) {
                report("onBlockBreak", t);
                return false;
            }
        }));
    }

    @Override
    public void onBlockPlace(final BlockPlace handler) {
        Objects.requireNonNull(handler);
        track(BlockEvent.EntityPlaceEvent.BUS, BlockEvent.EntityPlaceEvent.BUS.addListener(
                (Predicate<BlockEvent.EntityPlaceEvent>) event -> {
                    if (!onOwnSide(event.getLevel()) || event.getEntity() == null
                            || !(event.getLevel() instanceof Level level)) {
                        return false;
                    }
                    try {
                        return !handler.allow(event.getEntity(), level, event.getPos(), event.getPlacedBlock());
                    } catch (final Throwable t) {
                        report("onBlockPlace", t);
                        return false;
                    }
                }));
    }

    @Override
    public void onUseBlock(final UseBlock handler) {
        Objects.requireNonNull(handler);
        track(PlayerInteractEvent.RightClickBlock.BUS, PlayerInteractEvent.RightClickBlock.BUS.addListener(
                (Predicate<PlayerInteractEvent.RightClickBlock>) event -> {
                    if (!onOwnSide(event.getLevel())) {
                        return false;
                    }
                    try {
                        final InteractionResult result = handler.use(event.getEntity(), event.getHand(),
                                event.getPos(), event.getFace());
                        if (cancels(result)) {
                            event.setCancellationResult(result);
                            return true;
                        }
                    } catch (final Throwable t) {
                        report("onUseBlock", t);
                    }
                    return false;
                }));
    }

    @Override
    public void onUseItem(final UseItem handler) {
        Objects.requireNonNull(handler);
        track(PlayerInteractEvent.RightClickItem.BUS, PlayerInteractEvent.RightClickItem.BUS.addListener(
                (Predicate<PlayerInteractEvent.RightClickItem>) event -> {
                    if (!onOwnSide(event.getLevel())) {
                        return false;
                    }
                    try {
                        final InteractionResult result = handler.use(event.getEntity(), event.getHand(),
                                event.getItemStack());
                        if (cancels(result)) {
                            event.setCancellationResult(result);
                            return true;
                        }
                    } catch (final Throwable t) {
                        report("onUseItem", t);
                    }
                    return false;
                }));
    }

    @Override
    public void onUseEntity(final UseEntity handler) {
        Objects.requireNonNull(handler);
        track(PlayerInteractEvent.EntityInteractSpecific.BUS, PlayerInteractEvent.EntityInteractSpecific.BUS.addListener(
                (Predicate<PlayerInteractEvent.EntityInteractSpecific>) event -> {
                    if (!onOwnSide(event.getLevel())) {
                        return false;
                    }
                    try {
                        final InteractionResult result = handler.use(event.getEntity(), event.getHand(),
                                event.getTarget());
                        if (cancels(result)) {
                            event.setCancellationResult(result);
                            return true;
                        }
                    } catch (final Throwable t) {
                        report("onUseEntity", t);
                    }
                    return false;
                }));
    }

    @Override
    public void onAttack(final Attack handler) {
        Objects.requireNonNull(handler);
        track(AttackEntityEvent.BUS, AttackEntityEvent.BUS.addListener((Predicate<AttackEntityEvent>) event -> {
            final Player player = event.getEntity();
            if (!onOwnSide(player.level())) {
                return false;
            }
            try {
                return !handler.allow(player, event.getTarget());
            } catch (final Throwable t) {
                report("onAttack", t);
                return false;
            }
        }));
    }

    @Override
    public void onHurt(final Hurt handler) {
        Objects.requireNonNull(handler);
        track(LivingHurtEvent.BUS, LivingHurtEvent.BUS.addListener((Predicate<LivingHurtEvent>) event -> {
            if (!onOwnSide(event.getEntity().level())) {
                return false;
            }
            try {
                final float amount = handler.hurt(event.getEntity(), event.getSource(), event.getAmount());
                event.setAmount(amount);
                return amount <= 0.0F;
            } catch (final Throwable t) {
                report("onHurt", t);
                return false;
            }
        }));
    }

    @Override
    public void onDeath(final Death handler) {
        Objects.requireNonNull(handler);
        track(LivingDeathEvent.BUS, LivingDeathEvent.BUS.addListener((Predicate<LivingDeathEvent>) event -> {
            if (!onOwnSide(event.getEntity().level())) {
                return false;
            }
            try {
                if (handler.allow(event.getEntity(), event.getSource())) {
                    return false;
                }
                if (event.getEntity().getHealth() <= 0.0F) {
                    event.getEntity().setHealth(1.0F);
                }
                return true;
            } catch (final Throwable t) {
                report("onDeath", t);
                return false;
            }
        }));
    }

    @Override
    public void onChat(final Chat handler) {
        Objects.requireNonNull(handler);
        track(ServerChatEvent.BUS, ServerChatEvent.BUS.addListener((Predicate<ServerChatEvent>) event -> {
            try {
                final Component replaced = handler.chat(event.getPlayer(), event.getMessage());
                if (replaced == null) {
                    return true;
                }
                event.setMessage(replaced);
            } catch (final Throwable t) {
                report("onChat", t);
            }
            return false;
        }));
    }

    @Override
    public void onPlayerTick(final Consumer<Player> handler) {
        Objects.requireNonNull(handler);
        track(TickEvent.PlayerTickEvent.Post.BUS, TickEvent.PlayerTickEvent.Post.BUS.addListener(event -> {
            final Player player = event.player();
            if (!onOwnSide(player.level())) {
                return;
            }
            try {
                handler.accept(player);
            } catch (final Throwable t) {
                report("onPlayerTick", t);
            }
        }));
    }

    @Override
    public <E extends Event> void listen(final EventBus<E> bus, final Consumer<E> listener) {
        Objects.requireNonNull(listener);
        track(bus, bus.addListener(event -> {
            try {
                listener.accept(event);
            } catch (final Throwable t) {
                report(event.getClass().getSimpleName(), t);
            }
        }));
    }

    @Override
    public <E extends Event & Cancellable> void listenCancellable(final CancellableEventBus<E> bus,
                                                                  final Predicate<E> listener) {
        Objects.requireNonNull(listener);
        track(bus, bus.addListener((Predicate<E>) event -> {
            try {
                return listener.test(event);
            } catch (final Throwable t) {
                report(event.getClass().getSimpleName(), t);
                return false;
            }
        }));
    }

    public synchronized void dispose() {
        disposed = true;
        for (final Registration registration : registrations) {
            try {
                registration.bus.removeListener(registration.listener);
            } catch (final Throwable t) {
                logger.warn("Could not remove an interaction listener of {}", owner, t);
            }
        }
        registrations.clear();
    }
}
