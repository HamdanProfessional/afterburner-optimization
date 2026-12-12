package com.afterburner.loader.client;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.hot.HotModManager;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AfterburnerLoader.MODID, value = Dist.CLIENT)
public final class ClientHotModEvents {
    private static boolean autoLoadTried;

    private ClientHotModEvents() {}

    @SubscribeEvent
    public static void onClientTick(final TickEvent.ClientTickEvent.Post event) {
        final Minecraft client = Minecraft.getInstance();
        final HotModManager manager = HotModManager.get();

        ClientKeybindManager.get().init();
        ClientKeybindManager.get().tick();

        if (client.player == null) {
            autoLoadTried = false;
        } else if (!autoLoadTried) {
            autoLoadTried = true;
            manager.loadAll();
        }

        manager.tickClientMods();
        com.afterburner.loader.service.SchedulerImpl.tickAll(false);
        com.afterburner.loader.client.content.ClientContent.tick();
        if (manager.server() == null) {
            com.afterburner.loader.content.ContentManager.get().tick();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event) {
        autoLoadTried = false;
        ClientKeybindManager.get().releaseAll();
        ClientSync.onLeave();
    }
}
