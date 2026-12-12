package com.afterburner.loader.client;

import com.afterburner.loader.AfterburnerLoader;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = AfterburnerLoader.MODID, value = Dist.CLIENT)
public final class ClientKeybindEvents {
    private ClientKeybindEvents() {}

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event) {
        ClientKeybindManager.get().init();
    }

    @SubscribeEvent
    public static void onMouseButton(final InputEvent.MouseButton.Post event) {
        ClientKeybindManager.get().onMouseButton(event.getInfo().button(), event.getAction());
    }

    @SubscribeEvent
    public static void onScreenInitPre(final ScreenEvent.Init.Pre event) {
        if (event.getScreen() instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen) {
            ClientKeybindManager.get().prepareKeyBindsScreen();
        }
    }

    @SubscribeEvent
    public static void onScreenClosing(final ScreenEvent.Closing event) {
        if (event.getScreen() instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen) {
            ClientKeybindManager.get().syncFromMappings();
        }
    }
}
