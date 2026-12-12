package com.afterburner.loader;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.List;

@Mod.EventBusSubscriber(modid = AfterburnerLoader.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Config {
    public sealed interface Option permits BoolOption, IntOption {
        String key();

        String label();

        String tooltip();

        ForgeConfigSpec spec();
    }

    public record BoolOption(String key, String label, String tooltip, ForgeConfigSpec spec,
                             ForgeConfigSpec.BooleanValue value) implements Option {}

    public record IntOption(String key, String label, String tooltip, ForgeConfigSpec spec,
                            ForgeConfigSpec.IntValue value, int min, int max) implements Option {}

    private static final ForgeConfigSpec.Builder COMMON = new ForgeConfigSpec.Builder();

    private static final ForgeConfigSpec.BooleanValue AUTO_LOAD_HOT_MODS = COMMON
            .comment("Load every hot mod in mods/ when a server starts, and pick up new ones while it runs")
            .define("autoLoadHotMods", true);

    private static final ForgeConfigSpec.BooleanValue RELOAD_CHANGED_HOT_MODS = COMMON
            .comment("Reload a loaded hot mod automatically when its jar or folder changes on disk")
            .define("reloadChangedHotMods", true);

    private static final ForgeConfigSpec.IntValue SCAN_INTERVAL_SECONDS = COMMON
            .comment("How often (in seconds) mods/ is checked for new Forge mods and new or changed hot mods")
            .defineInRange("scanIntervalSeconds", 3, 1, 60);

    private static final ForgeConfigSpec.BooleanValue SYNC_TO_CLIENTS = COMMON
            .comment("Send hot content (block/item bindings and hot mod assets) to players joining from other computers")
            .define("syncToClients", true);

    private static final ForgeConfigSpec.IntValue PACK_DEBOUNCE_TICKS = COMMON
            .comment("Ticks to wait after hot content changes before regenerating the data and resource packs")
            .defineInRange("packDebounceTicks", 5, 1, 200);

    private static final ForgeConfigSpec.BooleanValue VERBOSE_LOGGING = COMMON
            .comment("Log extra diagnostic output from Afterburner Loader")
            .define("verboseLogging", false);

    private static final ForgeConfigSpec.BooleanValue MODRINTH_DOWNLOADS = COMMON
            .comment("Allow /afterburner modrinth to search Modrinth and download mods and datapacks (installing needs owner permission)")
            .define("modrinthDownloads", true);

    private static final ForgeConfigSpec.BooleanValue LIVE_LOAD_NEW_MODS = COMMON
            .comment("Load Forge mods put into mods/ into the running game, without a restart")
            .define("liveLoadNewMods", true);

    private static final ForgeConfigSpec.BooleanValue LEGACY_MODS = COMMON
            .comment("Translate Forge 1.21.x mods put into mods/legacy/ and load them into the running game (experimental)")
            .define("legacyMods", true);

    public static final ForgeConfigSpec COMMON_SPEC = COMMON.build();

    private static final ForgeConfigSpec.Builder CLIENT = new ForgeConfigSpec.Builder();

    private static final ForgeConfigSpec.BooleanValue RELOAD_TOASTS = CLIENT
            .comment("Show a toast when a hot mod is reloaded because its files changed")
            .define("reloadToasts", true);

    private static final ForgeConfigSpec.BooleanValue AUTO_RELOAD_RESOURCES = CLIENT
            .comment("Reload resources automatically when hot content changes (otherwise press F3+T)")
            .define("autoReloadResources", true);

    private static final ForgeConfigSpec.BooleanValue HOT_MOD_HUD = CLIENT
            .comment("Draw HUD layers added by hot mods")
            .define("hotModHud", true);

    public static final ForgeConfigSpec CLIENT_SPEC = CLIENT.build();

    public static volatile boolean autoLoadHotMods = true;
    public static volatile boolean reloadChangedHotMods = true;
    public static volatile int scanIntervalSeconds = 3;
    public static volatile boolean syncToClients = true;
    public static volatile int packDebounceTicks = 5;
    public static volatile boolean verboseLogging;
    public static volatile boolean modrinthDownloads = true;
    public static volatile boolean liveLoadNewMods = true;
    public static volatile boolean legacyMods = true;
    public static volatile boolean reloadToasts = true;
    public static volatile boolean autoReloadResources = true;
    public static volatile boolean hotModHud = true;

    public static final List<Option> OPTIONS = List.of(
            new BoolOption("autoLoadHotMods", "Auto-load hot mods",
                    "Load every hot mod in mods/ when a world starts, and pick up new ones while it runs.",
                    COMMON_SPEC, AUTO_LOAD_HOT_MODS),
            new BoolOption("reloadChangedHotMods", "Reload changed hot mods",
                    "Reload a hot mod automatically when its jar or folder changes on disk.",
                    COMMON_SPEC, RELOAD_CHANGED_HOT_MODS),
            new IntOption("scanIntervalSeconds", "Scan interval (seconds)",
                    "How often mods/ is checked for new Forge mods and new or changed hot mods.",
                    COMMON_SPEC, SCAN_INTERVAL_SECONDS, 1, 60),
            new BoolOption("syncToClients", "Sync to remote players",
                    "Send hot content and hot mod assets to players joining from other computers.",
                    COMMON_SPEC, SYNC_TO_CLIENTS),
            new IntOption("packDebounceTicks", "Pack rebuild delay (ticks)",
                    "Ticks to wait after hot content changes before rebuilding the generated packs.",
                    COMMON_SPEC, PACK_DEBOUNCE_TICKS, 1, 200),
            new BoolOption("verboseLogging", "Verbose logging",
                    "Log extra diagnostic output.",
                    COMMON_SPEC, VERBOSE_LOGGING),
            new BoolOption("modrinthDownloads", "Modrinth downloads",
                    "Allow /afterburner modrinth to search Modrinth and install mods and datapacks. Installed mods load into the running game.",
                    COMMON_SPEC, MODRINTH_DOWNLOADS),
            new BoolOption("liveLoadNewMods", "Load new mods live",
                    "Load Forge mods dropped into mods/ into the running game, without a restart.",
                    COMMON_SPEC, LIVE_LOAD_NEW_MODS),
            new BoolOption("legacyMods", "1.21 mods (experimental)",
                    "Translate Forge 1.21.x mods put into mods/legacy/ and load them into the running game. Parts that 26.3 changed too much stay missing; mods/legacy/report.txt lists them.",
                    COMMON_SPEC, LEGACY_MODS),
            new BoolOption("reloadToasts", "Reload toasts",
                    "Show a toast when a hot mod reloads because its files changed.",
                    CLIENT_SPEC, RELOAD_TOASTS),
            new BoolOption("autoReloadResources", "Auto-reload resources",
                    "Reload resources automatically when hot content changes. When off, press F3+T.",
                    CLIENT_SPEC, AUTO_RELOAD_RESOURCES),
            new BoolOption("hotModHud", "Hot mod HUD layers",
                    "Draw HUD layers added by hot mods.",
                    CLIENT_SPEC, HOT_MOD_HUD));

    private Config() {}

    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        refresh();
    }

    public static void refresh() {
        if (COMMON_SPEC.isLoaded()) {
            autoLoadHotMods = AUTO_LOAD_HOT_MODS.get();
            reloadChangedHotMods = RELOAD_CHANGED_HOT_MODS.get();
            scanIntervalSeconds = SCAN_INTERVAL_SECONDS.get();
            syncToClients = SYNC_TO_CLIENTS.get();
            packDebounceTicks = PACK_DEBOUNCE_TICKS.get();
            verboseLogging = VERBOSE_LOGGING.get();
            modrinthDownloads = MODRINTH_DOWNLOADS.get();
            liveLoadNewMods = LIVE_LOAD_NEW_MODS.get();
            legacyMods = LEGACY_MODS.get();
        }
        if (CLIENT_SPEC.isLoaded()) {
            reloadToasts = RELOAD_TOASTS.get();
            autoReloadResources = AUTO_RELOAD_RESOURCES.get();
            hotModHud = HOT_MOD_HUD.get();
        }
    }
}
