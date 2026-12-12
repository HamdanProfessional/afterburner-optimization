package com.afterburner.loader.client.hud;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.api.hud.HudLayer;
import com.afterburner.loader.api.hud.VanillaHud;
import com.afterburner.loader.service.HudBridge;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public final class ClientHud implements HudBridge {
    private static final ClientHud INSTANCE = new ClientHud();
    private static final Identifier LAYER_ID = Identifier.fromNamespaceAndPath(AfterburnerLoader.MODID, "hot_mod_layers");

    private final List<Entry> layers = new CopyOnWriteArrayList<>();
    private final Map<VanillaHud, Set<String>> hidden = new EnumMap<>(VanillaHud.class);

    private static final class Entry {
        private final String owner;
        private final String name;
        private final HudLayer layer;
        private volatile boolean failed;

        private Entry(final String owner, final String name, final HudLayer layer) {
            this.owner = owner;
            this.name = name;
            this.layer = layer;
        }
    }

    private ClientHud() {
        for (final VanillaHud element : VanillaHud.values()) {
            hidden.put(element, ConcurrentHashMap.newKeySet());
        }
    }

    public static void init() {
        HudBridge.install(INSTANCE);
        AddGuiOverlayLayersEvent.BUS.addListener(event -> INSTANCE.install(event.getLayeredDraw()));
    }

    private void install(final ForgeLayeredDraw draw) {
        draw.addBelow(ForgeLayeredDraw.POST_SLEEP_STACK, LAYER_ID, ForgeLayeredDraw.CHAT_OVERLAY, this::extract);
        for (final VanillaHud element : VanillaHud.values()) {
            draw.addConditionTo(Identifier.withDefaultNamespace(element.stack()),
                    Identifier.withDefaultNamespace(element.layer()), () -> hidden.get(element).isEmpty());
        }
    }

    private void extract(final GuiGraphicsExtractor graphics, final DeltaTracker delta) {
        if (layers.isEmpty() || !com.afterburner.loader.Config.hotModHud) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        final float partialTick = delta.getGameTimeDeltaPartialTick(false);
        for (final Entry entry : layers) {
            if (entry.failed) {
                continue;
            }
            final HudCanvasImpl canvas = new HudCanvasImpl(minecraft, graphics);
            try {
                entry.layer.render(canvas, partialTick);
            } catch (final Throwable t) {
                entry.failed = true;
                AfterburnerLoader.LOGGER.error("HUD layer '{}' of hot mod {} failed and was disabled", entry.name,
                        entry.owner, t);
            } finally {
                canvas.restore();
            }
        }
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public void addLayer(final String owner, final String name, final HudLayer layer) {
        removeLayer(owner, name);
        layers.add(new Entry(owner, name, layer));
    }

    @Override
    public void removeLayer(final String owner, final String name) {
        layers.removeIf(entry -> entry.owner.equals(owner) && entry.name.equals(name));
    }

    @Override
    public void removeOwner(final String owner) {
        layers.removeIf(entry -> entry.owner.equals(owner));
        hidden.values().forEach(owners -> owners.remove(owner));
    }

    @Override
    public void setHidden(final String owner, final VanillaHud element, final boolean hide) {
        if (hide) {
            hidden.get(element).add(owner);
        } else {
            hidden.get(element).remove(owner);
        }
    }

    @Override
    public void toast(final String title, final String description) {
        final Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> SystemToast.add(minecraft.gui.toastManager(),
                SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal(title == null ? "" : title),
                description == null || description.isEmpty() ? null : Component.literal(description)));
    }

    @Override
    public void actionBar(final String message) {
        final Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> minecraft.gui.hud.setOverlayMessage(Component.literal(message == null ? "" : message),
                false));
    }
}
