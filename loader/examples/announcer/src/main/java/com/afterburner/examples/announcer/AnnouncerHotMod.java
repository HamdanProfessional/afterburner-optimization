package com.afterburner.examples.announcer;

import com.afterburner.loader.api.HotMod;
import com.afterburner.loader.api.HotModContext;
import com.afterburner.loader.api.KeybindDefinition;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class AnnouncerHotMod implements HotMod {
    private HotModContext context;
    private int ticks;

    @Override
    public void onLoad(final HotModContext context) {
        this.context = context;
        context.logger().info("Announcer v{} loaded", context.version());

        context.registerCommand(Commands.literal("announce")
                .requires(source -> Commands.LEVEL_GAMEMASTERS.check(source.permissions()))
                .then(Commands.argument("message", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            final String message = StringArgumentType.getString(ctx, "message");
                            ctx.getSource().getServer().getPlayerList()
                                    .broadcastSystemMessage(Component.literal("[Announcer] " + message), false);
                            return 1;
                        })));

        context.registerKeybind(KeybindDefinition.builder("pulse", "Pulse", 5)
                .onPress(() -> context.logger().info("Announcer pulse pressed"))
                .onRelease(() -> context.logger().info("Announcer pulse released"))
                .build());
    }

    @Override
    public void onWorldJoin(final ServerPlayer player) {
        player.sendSystemMessage(Component.literal(
                "Announcer is live: try /announce <message>"));
    }

    @Override
    public void onServerTick(final MinecraftServer server) {
        if (++ticks % 600 == 0) {
            context.logger().info("Announcer heartbeat at tick {}", ticks);
        }
    }

    @Override
    public void onUnload() {
        if (context != null) {
            context.logger().info("Announcer unloaded");
        }
    }
}
