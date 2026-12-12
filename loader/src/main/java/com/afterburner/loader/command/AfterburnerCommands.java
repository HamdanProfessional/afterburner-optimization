package com.afterburner.loader.command;

import com.afterburner.loader.content.ContentManager;
import com.afterburner.loader.content.Contributions;
import com.afterburner.loader.hot.HotModContainer;
import com.afterburner.loader.hot.HotModManager;
import com.afterburner.loader.pack.GeneratedPacks;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class AfterburnerCommands {
    private static final Predicate<CommandSourceStack> ADMIN =
            source -> Commands.LEVEL_GAMEMASTERS.check(source.permissions());

    private AfterburnerCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> build(final HotModManager manager) {
        return Commands.literal("afterburner")
                .requires(ADMIN)
                .then(Commands.literal("list")
                        .executes(ctx -> list(ctx, manager)))
                .then(Commands.literal("load")
                        .then(Commands.argument("path", StringArgumentType.greedyString())
                                .executes(ctx -> load(ctx, manager))))
                .then(Commands.literal("unload")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(manager.ids(), builder))
                                .executes(ctx -> unload(ctx, manager))))
                .then(Commands.literal("reload")
                        .executes(ctx -> reloadAll(ctx, manager))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(manager.ids(), builder))
                                .executes(ctx -> reload(ctx, manager))))
                .then(Commands.literal("info")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(manager.ids(), builder))
                                .executes(ctx -> info(ctx, manager))))
                .then(Commands.literal("dir")
                        .executes(ctx -> {
                            final String dir = manager.modsDirectory().toString();
                            ctx.getSource().sendSuccess(() -> Component.literal("Mods folder (Forge mods and hot mods, checked every " + com.afterburner.loader.Config.scanIntervalSeconds + "s): " + dir), false);
                            return 1;
                        }))
                .then(Commands.literal("content")
                        .executes(ctx -> content(ctx, null))
                        .then(Commands.argument("owner", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(manager.ids(), builder))
                                .executes(ctx -> content(ctx, StringArgumentType.getString(ctx, "owner")))))
                .then(Commands.literal("slots")
                        .executes(ctx -> {
                            final String usage = ContentManager.get().describeSlots();
                            ctx.getSource().sendSuccess(() -> Component.literal("Slots used: " + usage), false);
                            return 1;
                        }))
                .then(Commands.literal("give")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("item", IdentifierArgument.id())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(giveableIds(), builder))
                                        .executes(ctx -> give(ctx, 1))
                                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 6400))
                                                .executes(ctx -> give(ctx, IntegerArgumentType.getInteger(ctx, "count")))))))
                .then(ModrinthCommands.build())
                .then(LiveModCommands.build())
                .then(Commands.literal("packs")
                        .executes(AfterburnerCommands::packs)
                        .then(Commands.literal("rebuild")
                                .executes(ctx -> {
                                    GeneratedPacks.forceRebuild();
                                    ctx.getSource().sendSuccess(() -> Component.literal(
                                            "Rebuilding the generated data and resource packs"), true);
                                    return 1;
                                })));
    }

    private static List<Identifier> giveableIds() {
        final ContentManager content = ContentManager.get();
        final List<Identifier> ids = new java.util.ArrayList<>();
        ids.addAll(content.boundItems().keySet());
        ids.addAll(content.boundBlocks().keySet());
        for (final Identifier fluid : content.boundFluids().keySet()) {
            ids.add(ContentManager.bucketId(fluid));
        }
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        return ids;
    }

    private static int content(final CommandContext<CommandSourceStack> ctx, final @Nullable String owner) {
        final CommandSourceStack source = ctx.getSource();
        final ContentManager content = ContentManager.get();
        final List<ContentManager.Definition> definitions = content.definitions().stream()
                .filter(definition -> owner == null || definition.owner().equals(owner))
                .toList();
        if (definitions.isEmpty()) {
            source.sendFailure(Component.literal(owner == null ? "No hot content is defined" : "No hot content from " + owner));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Hot content (" + definitions.size() + "):"), false);
        for (final ContentManager.Definition definition : definitions) {
            final Identifier slot = content.resolveId(definition.hotId().toString());
            final String type = definition.type().name().toLowerCase(java.util.Locale.ROOT);
            source.sendSuccess(() -> Component.literal(" - ")
                    .append(Component.literal(type).withStyle(ChatFormatting.GRAY))
                    .append(" " + definition.hotId() + " ")
                    .append(Component.literal("-> " + slot).withStyle(ChatFormatting.DARK_GRAY)), false);
        }
        for (final Contributions contributions : content.allContributions()) {
            if (owner != null && !contributions.owner().equals(owner)) {
                continue;
            }
            final int tags = contributions.tags().values().stream().mapToInt(Map::size).sum();
            final String summary = contributions.recipes().size() + " recipes, "
                    + contributions.advancements().size() + " advancements, "
                    + contributions.enchantments().size() + " enchantments, " + tags + " tags, "
                    + (contributions.dataJson().size() + contributions.dataText().size()) + " other data files";
            source.sendSuccess(() -> Component.literal(" " + contributions.owner() + ": " + summary)
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return definitions.size();
    }

    private static int give(final CommandContext<CommandSourceStack> ctx, final int count) throws CommandSyntaxException {
        final CommandSourceStack source = ctx.getSource();
        final Identifier hotId = IdentifierArgument.getId(ctx, "item");
        final Identifier slot = ContentManager.get().resolveId(hotId.toString());
        final Item item = slot == null ? null : BuiltInRegistries.ITEM.getOptional(slot).orElse(null);
        if (item == null || item == Items.AIR) {
            source.sendFailure(Component.literal("No hot item, block or bucket with id " + hotId));
            return 0;
        }
        final Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        for (final ServerPlayer player : targets) {
            int left = count;
            while (left > 0) {
                final ItemStack stack = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
                left -= stack.getCount();
                if (!player.getInventory().add(stack) || !stack.isEmpty()) {
                    player.drop(stack, false, Prediction.SERVER_ONLY);
                }
            }
            player.containerMenu.broadcastChanges();
        }
        final Component name = new ItemStack(item).getHoverName();
        source.sendSuccess(() -> Component.literal("Gave " + count + " ").append(name)
                .append(" to " + targets.size() + " player(s)"), true);
        return targets.size();
    }

    private static int packs(final CommandContext<CommandSourceStack> ctx) {
        for (final String line : GeneratedPacks.status()) {
            ctx.getSource().sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    private static int list(final CommandContext<CommandSourceStack> ctx, final HotModManager manager) {
        final CommandSourceStack source = ctx.getSource();
        final List<HotModContainer> mods = manager.snapshot();
        if (mods.isEmpty()) {
            source.sendSuccess(() -> Component.literal(
                    "No hot mods loaded. Drop jars into " + manager.modsDirectory()), false);
            return 0;
        }

        source.sendSuccess(() -> Component.literal("Loaded hot mods (" + mods.size() + "):"), false);
        for (final HotModContainer mod : mods) {
            source.sendSuccess(() -> Component.literal(" - " + mod.id() + " v" + mod.descriptor().version()
                    + " [" + mod.descriptor().side() + "] " + mod.source().getFileName()), false);
        }
        return mods.size();
    }

    private static int load(final CommandContext<CommandSourceStack> ctx, final HotModManager manager) {
        final String raw = StringArgumentType.getString(ctx, "path");
        final CommandSourceStack source = ctx.getSource();
        try {
            final HotModContainer mod = manager.loadPath(raw);
            source.sendSuccess(() -> Component.literal(
                    "Loaded " + mod.id() + " v" + mod.descriptor().version()), false);
            return 1;
        } catch (final Exception e) {
            final String message = e.getMessage() == null ? e.toString() : e.getMessage();
            source.sendFailure(Component.literal("Could not load '" + raw + "': " + message));
            return 0;
        }
    }

    private static int unload(final CommandContext<CommandSourceStack> ctx, final HotModManager manager) {
        final String id = StringArgumentType.getString(ctx, "id");
        final CommandSourceStack source = ctx.getSource();
        try {
            manager.unload(id);
            source.sendSuccess(() -> Component.literal("Unloaded " + id), false);
            return 1;
        } catch (final Exception e) {
            source.sendFailure(Component.literal(e.getMessage() == null ? e.toString() : e.getMessage()));
            return 0;
        }
    }

    private static int reload(final CommandContext<CommandSourceStack> ctx, final HotModManager manager) {
        final String id = StringArgumentType.getString(ctx, "id");
        final CommandSourceStack source = ctx.getSource();
        try {
            manager.reload(id);
            source.sendSuccess(() -> Component.literal("Reloaded " + id), false);
            return 1;
        } catch (final Exception e) {
            source.sendFailure(Component.literal(e.getMessage() == null ? e.toString() : e.getMessage()));
            return 0;
        }
    }

    private static int reloadAll(final CommandContext<CommandSourceStack> ctx, final HotModManager manager) {
        final CommandSourceStack source = ctx.getSource();
        final int[] failed = {0};
        final int count = manager.reloadAll(error -> {
            failed[0]++;
            source.sendFailure(Component.literal(error));
        });
        source.sendSuccess(() -> Component.literal(
                "Reloaded " + count + " hot mod(s)" + (failed[0] > 0 ? ", " + failed[0] + " failed" : "")), false);
        return count;
    }

    private static int info(final CommandContext<CommandSourceStack> ctx, final HotModManager manager) {
        final String id = StringArgumentType.getString(ctx, "id");
        final CommandSourceStack source = ctx.getSource();
        final HotModContainer mod = manager.get(id);
        if (mod == null) {
            source.sendFailure(Component.literal("No hot mod loaded with id '" + id + "'"));
            return 0;
        }

        source.sendSuccess(() -> Component.literal(mod.descriptor().name() + " v" + mod.descriptor().version()), false);
        if (!mod.descriptor().description().isBlank()) {
            source.sendSuccess(() -> Component.literal(mod.descriptor().description()), false);
        }
        if (!mod.descriptor().author().isBlank()) {
            source.sendSuccess(() -> Component.literal("Author: " + mod.descriptor().author()), false);
        }
        source.sendSuccess(() -> Component.literal("Side: " + mod.descriptor().side()), false);
        source.sendSuccess(() -> Component.literal("Source: " + mod.source()), false);
        source.sendSuccess(() -> Component.literal("Commands: "
                + (mod.commands().isEmpty() ? "none" : String.join(", ", mod.commands().keySet()))), false);
        return 1;
    }
}
