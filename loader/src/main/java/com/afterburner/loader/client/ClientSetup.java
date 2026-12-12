package com.afterburner.loader.client;

import com.afterburner.loader.Config;
import com.afterburner.loader.client.content.ClientContent;
import com.afterburner.loader.client.hud.ClientHud;
import com.afterburner.loader.hot.HotModManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

public final class ClientSetup {
    private ClientSetup() {}

    public static void init(final BusGroup modBusGroup) {
        ClientHud.init();
        ClientSync.init();
        ClientContent.init();
        com.afterburner.loader.legacy.runtime.LegacyCustomItemModel.register();
        HotModManager.get().setReloadNotifier(ClientSetup::reloadToast);
        LoadWarningRecovery.start();
    }

    public static void registerConfigScreen(final FMLJavaModLoadingContext context) {
        context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> new AfterburnerConfigScreen(parent)));
    }

    private static void reloadToast(final String id, final boolean success) {
        if (!Config.reloadToasts) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> SystemToast.add(minecraft.gui.toastManager(),
                SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.translatable(success ? "afterburner_loader.toast.reloaded" : "afterburner_loader.toast.reload_failed"),
                Component.literal(id)));
    }
}
