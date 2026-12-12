package com.afterburner.loader.forge;

import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

final class LiveLoadingOverlay extends LoadingOverlay {
    private static final int COVERED_FRAMES = 2;
    private static @Nullable LiveLoadingOverlay current;

    private final Progress progress;
    private final CompletableFuture<Void> covered = new CompletableFuture<>();
    private Component label;
    private long firstFrame = -1;
    private int coveredFrames;

    private LiveLoadingOverlay(final Minecraft minecraft, final Progress progress, final Component label) {
        super(minecraft, progress, error -> { }, true);
        this.progress = progress;
        this.label = label;
    }

    static CompletableFuture<Void> show(final String name) {
        final Minecraft minecraft = Minecraft.getInstance();
        final Component label = Component.translatableWithFallback("afterburner_loader.loading_mod", "Loading %s", name);
        final Overlay overlay = minecraft.gui.overlay();
        final LiveLoadingOverlay mine = current;
        if (mine != null && overlay == mine) {
            mine.label = label;
            return mine.covered;
        }
        if (overlay != null && !(overlay instanceof LoadingOverlay) || minecraft.getWindow().isIconified()) {
            return CompletableFuture.completedFuture(null);
        }
        final LiveLoadingOverlay shown = new LiveLoadingOverlay(minecraft, new Progress(), label);
        current = shown;
        minecraft.gui.setOverlay(shown);
        return shown.covered;
    }

    static boolean release() {
        final LiveLoadingOverlay mine = current;
        current = null;
        if (mine == null) {
            return false;
        }
        mine.progress.done.complete(null);
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.overlay() != mine) {
            return false;
        }
        minecraft.gui.setOverlay(null);
        return true;
    }

    static void coverAtOnce() {
        if (Minecraft.getInstance().gui.overlay() instanceof LoadingOverlay reload && !(reload instanceof LiveLoadingOverlay)) {
            try {
                Access.set(reload, LoadingOverlay.class, "fadeInStart", Util.getMillis() - FADE_IN_TIME - 1);
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.debug("Could not skip the reload screen's fade in", e);
            }
        }
    }

    static void hide() {
        final LiveLoadingOverlay mine = current;
        current = null;
        if (mine != null) {
            mine.progress.done.complete(null);
        }
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        final long now = Util.getMillis();
        if (firstFrame < 0) {
            firstFrame = now;
        }
        final float shown = Mth.clamp((now - firstFrame) / (float) FADE_IN_TIME, 0.0F, 1.0F);
        if (!progress.done.isDone() && shown > 0.05F) {
            final Font font = Minecraft.getInstance().font;
            graphics.text(font, label, (graphics.guiWidth() - font.width(label)) / 2, graphics.guiHeight() - font.lineHeight - 8,
                    ARGB.white(shown), false);
        }
        if (shown >= 1.0F && ++coveredFrames >= COVERED_FRAMES) {
            covered.complete(null);
        }
    }

    private static final class Progress implements ReloadInstance {
        final CompletableFuture<Void> done = new CompletableFuture<>();

        @Override
        public CompletableFuture<?> done() {
            return done;
        }

        @Override
        public float getActualProgress() {
            return 0.0F;
        }
    }
}
