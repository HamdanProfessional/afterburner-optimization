package com.afterburner.loader.command;

import com.afterburner.loader.Config;
import com.afterburner.loader.modrinth.ModrinthService;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;
import java.util.function.Predicate;

final class ModrinthCommands {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final Predicate<CommandSourceStack> OWNER = source -> Commands.LEVEL_OWNERS.check(source.permissions());

    private ModrinthCommands() {}

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        final ModrinthService service = ModrinthService.get();
        return Commands.literal("modrinth")
                .then(Commands.literal("search")
                        .then(Commands.argument("query", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    final String query = StringArgumentType.getString(ctx, "query");
                                    return start(ctx, "Searching Modrinth for '" + query + "'...", out -> service.search(query, out));
                                })))
                .then(Commands.literal("install")
                        .requires(OWNER)
                        .then(Commands.argument("project", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(service.searchSuggestions(), builder))
                                .executes(ctx -> install(ctx, service, null))
                                .then(Commands.argument("version", StringArgumentType.word())
                                        .executes(ctx -> install(ctx, service, StringArgumentType.getString(ctx, "version"))))))
                .then(Commands.literal("update")
                        .requires(OWNER)
                        .executes(ctx -> start(ctx, "Checking Modrinth for updates...", out -> service.update(null, false, out)))
                        .then(Commands.literal("all")
                                .executes(ctx -> start(ctx, "Updating every mod and datapack from Modrinth...", out -> service.update(null, true, out))))
                        .then(Commands.argument("project", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(service.installedSuggestions(), builder))
                                .executes(ctx -> {
                                    final String project = StringArgumentType.getString(ctx, "project");
                                    return start(ctx, "Checking Modrinth for a newer " + project + "...",
                                            out -> service.update(project, true, out));
                                })))
                .then(Commands.literal("remove")
                        .requires(OWNER)
                        .then(Commands.argument("project", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(service.installedSuggestions(), builder))
                                .executes(ctx -> {
                                    final String project = StringArgumentType.getString(ctx, "project");
                                    return start(ctx, "Removing " + project + "...", out -> service.remove(project, out));
                                })))
                .then(Commands.literal("installed")
                        .executes(ctx -> start(ctx, "Looking up installed mods and datapacks on Modrinth...", service::listInstalled)));
    }

    private static int install(final CommandContext<CommandSourceStack> ctx, final ModrinthService service,
                               final @Nullable String version) {
        final String project = StringArgumentType.getString(ctx, "project");
        return start(ctx, "Installing " + project + (version == null ? "" : " " + version) + " from Modrinth...",
                out -> service.install(project, version, out));
    }

    private static int start(final CommandContext<CommandSourceStack> ctx, final String message,
                             final Consumer<ModrinthService.Feedback> job) {
        final CommandSourceStack source = ctx.getSource();
        if (!Config.modrinthDownloads) {
            source.sendFailure(Component.literal("Modrinth downloads are turned off in the Afterburner Loader settings"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(message), false);
        job.accept(feedback(source));
        return 1;
    }

    private static ModrinthService.Feedback feedback(final CommandSourceStack source) {
        final MinecraftServer server = source.getServer();
        final boolean console = !source.isPlayer() && "Server".equals(source.getTextName());
        return new ModrinthService.Feedback() {
            @Override
            public void info(final Component message) {
                if (!console) {
                    LOGGER.info("[Modrinth] {}", message.getString());
                }
                server.execute(() -> source.sendSuccess(() -> message, false));
            }

            @Override
            public void error(final Component message) {
                if (!console) {
                    LOGGER.warn("[Modrinth] {}", message.getString());
                }
                server.execute(() -> source.sendFailure(message));
            }
        };
    }
}
