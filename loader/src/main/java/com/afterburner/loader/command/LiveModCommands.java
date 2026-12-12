package com.afterburner.loader.command;

import com.afterburner.loader.forge.LiveForgeMods;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.concurrent.CompletionException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.loading.FMLPaths;

final class LiveModCommands {
    private LiveModCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("forge")
                .then(Commands.literal("load")
                        .then(Commands.argument("jar", StringArgumentType.greedyString())
                                .executes(LiveModCommands::load)))
                .then(Commands.literal("list")
                        .executes(LiveModCommands::list));
    }

    static Path resolve(final String raw) {
        final String cleaned = raw.strip().replaceAll("^\"|\"$", "");
        final Path path = Path.of(cleaned);
        if (path.isAbsolute()) {
            return path;
        }
        final Path inMods = FMLPaths.MODSDIR.get().resolve(cleaned);
        return Files.exists(inMods) ? inMods : FMLPaths.GAMEDIR.get().resolve(cleaned);
    }

    private static int load(final CommandContext<CommandSourceStack> ctx) {
        final CommandSourceStack source = ctx.getSource();
        final Path jar = resolve(StringArgumentType.getString(ctx, "jar"));
        source.sendSuccess(() -> Component.literal("Loading " + jar.getFileName() + "...").withStyle(ChatFormatting.GRAY), false);
        LiveForgeMods.load(jar).whenComplete((result, error) -> source.getServer().execute(() -> {
            if (error != null) {
                final Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                source.sendFailure(Component.literal("Could not load " + jar.getFileName() + ": " + cause.getMessage()));
                return;
            }
            source.sendSuccess(() -> Component.literal("Loaded " + result.name() + " (" + result.summary() + ")")
                    .withStyle(ChatFormatting.GREEN), true);
            for (final String warning : result.warnings()) {
                source.sendSuccess(() -> Component.literal(" ! " + warning).withStyle(ChatFormatting.YELLOW), false);
            }
            try {
                final Path copy = LiveForgeMods.keepForNextStart(result);
                if (copy != null) {
                    source.sendSuccess(() -> Component.literal("Copied it into mods/ so it loads at the next start too")
                            .withStyle(ChatFormatting.GRAY), false);
                }
            } catch (final java.io.IOException e) {
                source.sendFailure(Component.literal("Could not copy " + jar.getFileName() + " into mods/ (" + e.getMessage()
                        + "); it is not loaded at the next start unless you put it there"));
            }
        }));
        return 1;
    }

    private static int list(final CommandContext<CommandSourceStack> ctx) {
        final Collection<LiveForgeMods.Result> loaded = LiveForgeMods.loaded();
        ctx.getSource().sendSuccess(() -> Component.literal("Forge mods loaded live (" + loaded.size() + "):"), false);
        for (final LiveForgeMods.Result result : loaded) {
            final String along = result.modIds().size() > 1
                    ? " (with " + String.join(", ", result.modIds().subList(1, result.modIds().size())) + ")"
                    : "";
            ctx.getSource().sendSuccess(() -> Component.literal(" - " + result.name() + along + ": " + result.summary())
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return loaded.size();
    }
}
