package com.afterburner.loader.client;

import com.afterburner.loader.forge.LegacyMods;
import com.afterburner.loader.forge.LiveForgeMods;
import com.afterburner.loader.modrinth.ModrinthService;
import com.afterburner.loader.modrinth.ModrinthService.ServerInstall;
import com.afterburner.loader.modrinth.ModrinthService.ServerMod;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.LoadingDotsText;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraftforge.client.gui.ModMismatchDisconnectedScreen;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.NetworkContext;
import net.minecraftforge.network.packets.ModVersions;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;

public final class ServerModsScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final String PREFIX = "afterburner_loader.server_mods.";
    private static final Set<String> NOT_MODS = Set.of("minecraft", "forge", "fml", "c");
    private static final int SHOWN = 6;
    private static final int LOG_LINES = 9;
    private static final boolean AUTO_ACCEPT = Boolean.getBoolean("afterburner_loader.acceptServerMods");

    private enum State { ASK, WORKING, DONE, LOADING }

    private final Screen parent;
    private final Screen details;
    private final @Nullable ServerData server;
    private final NetworkContext.NetworkMismatchData data;
    private final List<ServerMod> mods;
    private final List<String> otherVersions;
    private final List<Component> log = new ArrayList<>();
    private State state = State.ASK;
    private @Nullable ServerInstall result;
    private boolean left;
    private boolean legacyStarted;

    private ServerModsScreen(final Screen parent, final Screen details, final @Nullable ServerData server,
                             final List<ServerMod> mods, final List<String> otherVersions,
                             final NetworkContext.NetworkMismatchData data) {
        super(Component.translatable(PREFIX + "title"));
        this.parent = parent;
        this.details = details;
        this.server = server;
        this.mods = mods;
        this.otherVersions = otherVersions;
        this.data = data;
    }

    public static @Nullable Screen offer(final Connection connection, final Screen parent, final @Nullable ServerData server,
                                         final Component reason) {
        try {
            final NetworkContext.NetworkMismatchData data = NetworkContext.get(connection).getMismatchs();
            if (data == null || !data.fromServer()) {
                return null;
            }
            final List<ServerMod> missing = missingMods(data);
            if (missing.isEmpty()) {
                return null;
            }
            final Screen details = new ModMismatchDisconnectedScreen(parent, CommonComponents.CONNECT_FAILED, reason, data);
            LOGGER.info("The server has mods this game lacks: {}", missing.stream().map(ServerMod::label).toList());
            final ServerModsScreen screen = new ServerModsScreen(parent, details, server, missing, otherVersions(data), data);
            if (LegacyMods.hasPending()) {
                screen.state = State.LOADING;
            }
            return screen;
        } catch (final RuntimeException | LinkageError e) {
            LOGGER.warn("Could not offer the server's mods; showing the usual screen", e);
            return null;
        }
    }

    private static List<ServerMod> missingMods(final NetworkContext.NetworkMismatchData data) {
        final Map<String, ModVersions.Info> serverMods = data.mods() == null ? Map.of() : data.mods();
        final Map<String, ServerMod> missing = new LinkedHashMap<>();
        for (final Identifier channel : data.missing()) {
            final String id = channel.getNamespace();
            if (NOT_MODS.contains(id) || missing.containsKey(id) || ModList.isLoaded(id) || LiveForgeMods.isLiveLoaded(id)) {
                continue;
            }
            final ModVersions.Info info = serverMods.get(id);
            missing.put(id, new ServerMod(id, info == null ? id : info.name(), info == null ? null : info.version()));
        }
        return new ArrayList<>(missing.values());
    }

    private static List<String> otherVersions(final NetworkContext.NetworkMismatchData data) {
        final Map<String, ModVersions.Info> serverMods = data.mods() == null ? Map.of() : data.mods();
        final List<String> names = new ArrayList<>();
        for (final Identifier channel : data.mismatched().keySet()) {
            final ModVersions.Info info = serverMods.get(channel.getNamespace());
            final String name = info == null ? channel.getNamespace() : info.name() + " " + info.version();
            if (!names.contains(name)) {
                names.add(name);
            }
        }
        return names;
    }

    @Override
    protected void init() {
        final int y = Math.min(height - 28, top() + textHeight() + 12);
        switch (state) {
            case ASK -> {
                final int w = Math.min(130, (width - 24) / 3);
                final int x = width / 2 - (w * 3 + 8) / 2;
                addRenderableWidget(Button.builder(Component.translatable(PREFIX + "install"), button -> install())
                        .bounds(x, y, w, 20).build());
                addRenderableWidget(Button.builder(Component.translatable(PREFIX + "details"),
                        button -> minecraft.gui.setScreen(details)).bounds(x + w + 4, y, w, 20).build());
                addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                        .bounds(x + 2 * (w + 4), y, w, 20).build());
                if (AUTO_ACCEPT) {
                    minecraft.execute(this::install);
                }
            }
            case WORKING -> addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                    .bounds(width / 2 - 75, y, 150, 20).build());
            case LOADING -> {
                addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                        .bounds(width / 2 - 75, y, 150, 20).build());
                if (!legacyStarted) {
                    legacyStarted = true;
                    minecraft.execute(this::loadLegacyNow);
                }
            }
            case DONE -> {
                final boolean partly = result != null && !result.installed().isEmpty() && server != null;
                final int w = Math.min(130, (width - 24) / 3);
                final int count = partly ? 3 : 2;
                int x = width / 2 - (w * count + 4 * (count - 1)) / 2;
                if (partly) {
                    addRenderableWidget(Button.builder(Component.translatable(PREFIX + "join_anyway"), button -> join())
                            .bounds(x, y, w, 20).build());
                    x += w + 4;
                }
                addRenderableWidget(Button.builder(Component.translatable(PREFIX + "details"),
                        button -> minecraft.gui.setScreen(details)).bounds(x, y, w, 20).build());
                addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                        .bounds(x + w + 4, y, w, 20).build());
            }
        }
    }

    @Override
    public void onClose() {
        left = true;
        minecraft.gui.setScreen(parent);
    }

    private void install() {
        if (state != State.ASK) {
            return;
        }
        state = State.WORKING;
        rebuildWidgets();
        final ModrinthService.Feedback feedback = new ModrinthService.Feedback() {
            @Override
            public void info(final Component message) {
                LOGGER.info("[Server mods] {}", message.getString());
                Minecraft.getInstance().execute(() -> log.add(message));
            }

            @Override
            public void error(final Component message) {
                LOGGER.warn("[Server mods] {}", message.getString());
                Minecraft.getInstance().execute(() -> log.add(message.copy().withStyle(ChatFormatting.RED)));
            }
        };
        ModrinthService.get().installServerMods(mods, feedback).whenComplete((done, error) -> Minecraft.getInstance().execute(() -> {
            if (error != null) {
                final Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                LOGGER.warn("Installing the server's mods failed", cause);
                log.add(Component.literal(cause.getMessage() == null ? cause.toString() : cause.getMessage())
                        .withStyle(ChatFormatting.RED));
            }
            result = done;
            LOGGER.info("Server mods: installed {}, not found {}, restart {}", done == null ? List.of() : done.installed(),
                    done == null ? List.of() : done.notFound(), done != null && done.restart());
            if (done != null && done.canJoin() && server != null && !left) {
                join();
                return;
            }
            state = State.DONE;
            if (!left && minecraft.gui.screen() == this) {
                rebuildWidgets();
            }
        }));
    }

    private void loadLegacyNow() {
        if (left) {
            return;
        }
        LOGGER.info("Loading the 1.21 mods in mods/legacy before offering the server's mods");
        LegacyMods.loadPendingNow(() -> {
            if (left) {
                return;
            }
            final List<ServerMod> remaining = missingMods(data);
            LOGGER.info("Server mods: after loading mods/legacy, still missing {}",
                    remaining.stream().map(ServerMod::label).toList());
            if (remaining.isEmpty()) {
                if (server != null) {
                    join();
                    return;
                }
                result = new ServerInstall(List.of(), List.of(), false);
                state = State.DONE;
            } else {
                mods.clear();
                mods.addAll(remaining);
                state = State.ASK;
            }
            if (minecraft.gui.screen() == this) {
                rebuildWidgets();
            }
        });
    }

    private void join() {
        if (server == null) {
            return;
        }
        LOGGER.info("Joining {} again", server.ip);
        ConnectScreen.startConnecting(parent, minecraft, ServerAddress.parseString(server.ip), server, false, null);
    }

    private List<FormattedCharSequence> lines() {
        final int maxWidth = Math.min(width - 40, 360);
        final List<FormattedCharSequence> lines = new ArrayList<>();
        switch (state) {
            case ASK -> {
                lines.addAll(font.split(Component.translatable(PREFIX + "missing"), maxWidth));
                for (int i = 0; i < mods.size() && i < SHOWN; i++) {
                    lines.add(Component.literal(mods.get(i).label()).withStyle(ChatFormatting.YELLOW).getVisualOrderText());
                }
                if (mods.size() > SHOWN) {
                    lines.add(Component.translatable(PREFIX + "more", mods.size() - SHOWN).withStyle(ChatFormatting.GRAY)
                            .getVisualOrderText());
                }
                if (!otherVersions.isEmpty()) {
                    lines.addAll(font.split(Component.translatable(PREFIX + "versions", String.join(", ", otherVersions))
                            .withStyle(ChatFormatting.GRAY), maxWidth));
                }
                lines.add(FormattedCharSequence.EMPTY);
                lines.addAll(font.split(Component.translatable(PREFIX + "question"), maxWidth));
            }
            case LOADING -> lines.addAll(font.split(Component.translatable(PREFIX + "legacy"), maxWidth));
            case WORKING, DONE -> {
                final List<FormattedCharSequence> logLines = new ArrayList<>();
                for (final Component line : log) {
                    logLines.addAll(font.split(line, maxWidth));
                }
                lines.addAll(logLines.subList(Math.max(0, logLines.size() - LOG_LINES), logLines.size()));
                if (state == State.WORKING) {
                    lines.add(Component.translatable(PREFIX + "working", LoadingDotsText.get(Util.getMillis()))
                            .withStyle(ChatFormatting.GRAY).getVisualOrderText());
                } else if (result != null) {
                    final String key = result.restart() ? "restart" : !result.notFound().isEmpty() ? "not_found"
                            : server == null ? "join_yourself" : "failed";
                    lines.add(FormattedCharSequence.EMPTY);
                    lines.addAll(font.split(Component.translatable(PREFIX + key).withStyle(ChatFormatting.GOLD), maxWidth));
                }
            }
        }
        return lines;
    }

    private int textHeight() {
        return 20 + Math.max(lines().size(), state == State.ASK ? 0 : LOG_LINES + 3) * 10;
    }

    private int top() {
        return Math.max(10, (height - textHeight() - 32) / 2);
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int y = top();
        final Component heading = switch (state) {
            case ASK -> title;
            case LOADING -> Component.translatable(PREFIX + "legacy_title");
            case WORKING, DONE -> Component.translatable(PREFIX + "installing");
        };
        graphics.centeredText(font, heading, width / 2, y, -1);
        y += 20;
        for (final FormattedCharSequence line : lines()) {
            graphics.centeredText(font, line, width / 2, y, 0xFFE0E0E0);
            y += 10;
        }
    }
}
