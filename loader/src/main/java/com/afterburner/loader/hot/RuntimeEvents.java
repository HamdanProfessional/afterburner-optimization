package com.afterburner.loader.hot;

import com.afterburner.loader.AfterburnerLoader;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AfterburnerLoader.MODID)
public final class RuntimeEvents {
    private RuntimeEvents() {}

    @SubscribeEvent
    public static void onRegisterCommands(final RegisterCommandsEvent event) {
        HotModManager.get().onRegisterCommands(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event) {
        com.afterburner.loader.content.ContentManager.get().setServer(event.getServer());
        com.afterburner.loader.service.ServerHudImpl.purgeStale(event.getServer());
        HotModManager.get().onServerStarted(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event) {
        HotModManager.get().onServerStopping();
        com.afterburner.loader.content.ContentManager.get().setServer(null);
    }

    @SubscribeEvent
    public static void onServerTick(final TickEvent.ServerTickEvent.Post event) {
        com.afterburner.loader.content.ContentManager.get().tick();
        HotModManager.get().onServerTick(event.server());
        com.afterburner.loader.service.SchedulerImpl.tickAll(true);
        com.afterburner.loader.service.ServerHudImpl.tickAll(event.server());
        com.afterburner.loader.pack.GeneratedPacks.tickServer(event.server());
        com.afterburner.loader.network.AfterburnerNetwork.tick(event.server());
        com.afterburner.loader.forge.LiveDimensions.tick(event.server());
    }

    @SubscribeEvent
    public static void onPlayerJoin(final PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            HotModManager.get().onPlayerJoin(player);
            com.afterburner.loader.network.AfterburnerNetwork.onPlayerJoin(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLeave(final PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            HotModManager.get().onPlayerLeave(player);
        }
    }

    @SubscribeEvent
    public static void onTagsUpdated(final net.minecraftforge.event.TagsUpdatedEvent event) {
        com.afterburner.loader.content.ContentManager.get().refreshAllItems();
    }
}
