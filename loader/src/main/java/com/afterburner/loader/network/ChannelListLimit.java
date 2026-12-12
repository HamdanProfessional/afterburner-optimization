package com.afterburner.loader.network;

import com.afterburner.loader.AfterburnerLoader;
import net.minecraftforge.common.ForgeConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.server.ServerAboutToStartEvent;

public final class ChannelListLimit {
    static final long FLOOR = 64 * 1024;

    private static volatile boolean looked;
    private static ForgeConfigSpec.LongValue limit;

    private ChannelListLimit() {}

    public static void init() {
        ServerAboutToStartEvent.BUS.addListener(event -> apply());
    }

    public static void apply() {
        final ForgeConfigSpec.LongValue setting = setting();
        if (setting == null) return;
        try {
            final long current = setting.get();
            if (current < FLOOR) {
                setting.set(FLOOR);
                AfterburnerLoader.LOGGER.info("Raised Forge's channelListLimit from {} to {} bytes so large modpacks can connect",
                        current, FLOOR);
            }
        } catch (final RuntimeException e) {
            AfterburnerLoader.LOGGER.debug("Could not adjust Forge's channelListLimit", e);
        }
    }

    private static ForgeConfigSpec.LongValue setting() {
        if (!looked) {
            try {
                if (ForgeConfig.Common.class.getField("channelListLimit").get(ForgeConfig.COMMON) instanceof ForgeConfigSpec.LongValue value) {
                    limit = value;
                }
            } catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
            }
            if (limit == null) {
                AfterburnerLoader.LOGGER.info("This Forge has no channelListLimit setting, so there is no channel list limit to raise");
            }
            looked = true;
        }
        return limit;
    }
}
