package com.afterburner.loader.client;

import com.afterburner.loader.Config;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.content.ContentRegistration;
import com.afterburner.loader.content.SlotConfig;
import com.afterburner.loader.hot.HotModManager;
import com.mojang.blaze3d.Blaze3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

public final class AfterburnerConfigScreen extends OptionsSubScreen {
    private static final String PREFIX = "afterburner_loader.config.";

    private final Map<Config.Option, Object> changes = new LinkedHashMap<>();
    private @Nullable SlotConfig slotFile;
    private boolean slotsChanged;

    public AfterburnerConfigScreen(final Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable(PREFIX + "title"));
    }

    @Override
    protected void addOptions() {
        if (list == null) {
            return;
        }
        list.addHeader(Component.translatable("afterburner_loader.modrinth.title"));
        final Button modrinth = Button.builder(Component.translatable("afterburner_loader.modrinth.open"),
                        button -> minecraft.gui.setScreen(new ModrinthScreen(this)))
                .tooltip(Tooltip.create(Component.translatable(Config.modrinthDownloads
                        ? "afterburner_loader.modrinth.open.tooltip" : "afterburner_loader.modrinth.disabled")))
                .build();
        modrinth.active = Config.modrinthDownloads;
        list.addBig(modrinth);
        ForgeConfigSpec section = null;
        final List<OptionInstance<?>> row = new ArrayList<>();
        for (final Config.Option option : Config.OPTIONS) {
            if (!option.spec().isLoaded()) {
                continue;
            }
            if (option.spec() != section) {
                flush(row);
                section = option.spec();
                list.addHeader(Component.translatable(PREFIX + (section == Config.CLIENT_SPEC ? "client" : "common")));
            }
            row.add(instance(option));
        }
        flush(row);
        addSlotPools(row);
    }

    private void addSlotPools(final List<OptionInstance<?>> row) {
        final SlotConfig started = ContentRegistration.registeredSizes();
        if (list == null || started == null) {
            return;
        }
        final SlotConfig onDisk = SlotConfig.read();
        final SlotConfig registered = ContentRegistration.hasPools() ? started : onDisk;
        list.addHeader(Component.translatable(PREFIX + "slots"));
        for (final BlockKind kind : BlockKind.values()) {
            slotPool(row, kind.id(), registered.blocks(kind), onDisk.blocks(kind), SlotConfig.MAX_POOL,
                    value -> onDisk.setBlocks(kind, value));
        }
        slotPool(row, "items", registered.items(), onDisk.items(), SlotConfig.MAX_POOL, onDisk::setItems);
        slotPool(row, "fluids", registered.fluids(), onDisk.fluids(), SlotConfig.MAX_FLUIDS, onDisk::setFluids);
        slotPool(row, "effects", registered.effects(), onDisk.effects(), SlotConfig.MAX_POOL, onDisk::setEffects);
        flush(row);
        slotFile = onDisk;
    }

    private void slotPool(final List<OptionInstance<?>> row, final String pool, final int registered, final int onDisk,
                          final int max, final IntConsumer set) {
        if (registered >= max) {
            return;
        }
        final int top = Math.min(max, Math.max(onDisk, Math.max(1024, registered * 8)));
        final String caption = PREFIX + "slots." + pool;
        final Tooltip tooltip = Tooltip.create(Component.translatable(PREFIX + "slots.tooltip", registered));
        row.add(new OptionInstance<>(caption, value -> tooltip,
                (label, value) -> Options.genericValueLabel(label, value),
                new OptionInstance.IntRange(registered, top), Math.clamp(onDisk, registered, top), value -> {
                    set.accept(value);
                    slotsChanged = true;
                }));
    }

    private void flush(final List<OptionInstance<?>> row) {
        if (list != null && !row.isEmpty()) {
            list.addSmall(row.toArray(OptionInstance[]::new));
        }
        row.clear();
    }

    private OptionInstance<?> instance(final Config.Option option) {
        final String caption = PREFIX + option.key();
        final OptionInstance.TooltipSupplier<Object> tooltip = value ->
                Tooltip.create(Component.translatableWithFallback(caption + ".tooltip", option.tooltip()));
        return switch (option) {
            case Config.BoolOption bool -> OptionInstance.createBoolean(caption, tooltip::apply,
                    bool.value().get(), value -> changes.put(option, value));
            case Config.IntOption number -> new OptionInstance<>(caption, tooltip::apply,
                    (label, value) -> Options.genericValueLabel(label, value),
                    new OptionInstance.IntRange(number.min(), number.max()),
                    Math.clamp(number.value().get(), number.min(), number.max()),
                    value -> changes.put(option, value));
        };
    }

    @Override
    protected void addFooter() {
        final LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        footer.addChild(Button.builder(Component.translatable(PREFIX + "open_folder"), button -> openHotMods())
                .tooltip(Tooltip.create(Component.literal(HotModManager.get().modsDirectory().toString())))
                .width(150)
                .build());
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(150).build());
    }

    private static void openHotMods() {
        final Path directory = HotModManager.get().modsDirectory();
        try {
            Files.createDirectories(directory);
        } catch (final IOException ignored) {
        }
        Blaze3D.openPath(directory);
    }

    @Override
    public void removed() {
        super.removed();
        if (slotsChanged && slotFile != null) {
            slotFile.save();
            slotsChanged = false;
        }
        if (changes.isEmpty()) {
            return;
        }
        for (final Map.Entry<Config.Option, Object> change : changes.entrySet()) {
            switch (change.getKey()) {
                case Config.BoolOption bool -> bool.value().set((Boolean) change.getValue());
                case Config.IntOption number -> number.value().set((Integer) change.getValue());
            }
        }
        changes.keySet().stream().map(Config.Option::spec).distinct().forEach(ForgeConfigSpec::save);
        changes.clear();
        Config.refresh();
    }
}
