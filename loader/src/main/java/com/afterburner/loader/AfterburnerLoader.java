package com.afterburner.loader;

import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(AfterburnerLoader.MODID)
public final class AfterburnerLoader {
    public static final String MODID = "afterburner_loader";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AfterburnerLoader(FMLJavaModLoadingContext context) {
        var modBusGroup = context.getModBusGroup();

        FMLCommonSetupEvent.getBus(modBusGroup).addListener(this::commonSetup);

        com.afterburner.loader.hot.HotModFiles.moveOldFolder();
        com.afterburner.loader.content.ContentRegistration.register(modBusGroup, com.afterburner.loader.content.SlotConfig.load(),
                com.afterburner.loader.hot.HotModFiles.anyPresent() || com.afterburner.loader.hot.HotModFiles.anyLegacyPresent());
        com.afterburner.loader.pack.GeneratedPacks.init();
        com.afterburner.loader.pack.GlobalDatapacks.init();
        com.afterburner.loader.content.item.ItemLogic.registerEvents();
        com.afterburner.loader.content.fluid.FluidLogic.registerEvents();
        com.afterburner.loader.command.HotIdCommands.register();
        com.afterburner.loader.network.AfterburnerNetwork.init();
        com.afterburner.loader.network.ChannelListLimit.init();
        com.afterburner.loader.forge.LiveForgeMods.init();
        com.afterburner.loader.modrinth.ModrinthService.get().startHelper();
        com.afterburner.loader.hot.HotModManager.get().startScanning();

        context.registerConfig(ModConfig.Type.COMMON, Config.COMMON_SPEC);
        context.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);

        if (net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient()) {
            com.afterburner.loader.client.ClientSetup.init(modBusGroup);
            com.afterburner.loader.client.ClientSetup.registerConfigScreen(context);
        }
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(com.afterburner.loader.content.ContentRegistration::resolveFluids);
        com.afterburner.loader.network.ChannelListLimit.apply();
        LOGGER.info("Afterburner Loader initialized");
        LOGGER.info("Mods folder, scanned for new Forge mods and hot mods: {}", com.afterburner.loader.hot.HotModManager.get().modsDirectory());

        if (Config.verboseLogging) {
            LOGGER.info("Verbose logging is enabled");
        }
    }

    @Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
    public static final class ClientModEvents {
        private ClientModEvents() {}

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            com.afterburner.loader.hot.HotModManager.get().setClientExecutor(net.minecraft.client.Minecraft.getInstance());
            LOGGER.info("Afterburner Loader client setup complete");
        }
    }
}
