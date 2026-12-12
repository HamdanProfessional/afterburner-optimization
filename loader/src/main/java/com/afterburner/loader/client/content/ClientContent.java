package com.afterburner.loader.client.content;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.FluidSpec;
import com.afterburner.loader.api.content.ItemSpec;
import com.afterburner.loader.content.BlockSlot;
import com.afterburner.loader.content.ContentManager;
import com.afterburner.loader.content.ContentRegistration;
import com.afterburner.loader.content.ContentSlot;
import com.afterburner.loader.content.FluidSlot;
import com.afterburner.loader.content.ItemSlot;
import com.afterburner.loader.pack.GeneratedPacks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class ClientContent {
    private static final Identifier WATER_STILL = Identifier.withDefaultNamespace("block/water_still");
    private static final Identifier WATER_FLOW = Identifier.withDefaultNamespace("block/water_flow");

    private static int seenBindingRevision = -1;
    private static Field cachedParameters;

    private ClientContent() {}

    public static void init() {
        ModelEvent.BakeFluidModels.BUS.addListener(ClientContent::bakeFluids);
        BuildCreativeModeTabContentsEvent.BUS.addListener(ClientContent::buildTab);
    }

    public static void tick() {
        final int revision = ContentManager.get().bindingRevision();
        if (revision != seenBindingRevision) {
            seenBindingRevision = revision;
            invalidateCreativeTabs();
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.overlay() == null) {
            GeneratedPacks.tickClient(() -> {
                if (!com.afterburner.loader.Config.autoReloadResources) {
                    AfterburnerLoader.LOGGER.info("Hot content changed; resources not reloaded (autoReloadResources is off)");
                    net.minecraft.client.gui.components.toasts.SystemToast.add(minecraft.gui.toastManager(),
                            net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                            net.minecraft.network.chat.Component.translatable("afterburner_loader.toast.resources_changed"),
                            net.minecraft.network.chat.Component.translatable("afterburner_loader.toast.press_reload"));
                    return;
                }
                AfterburnerLoader.LOGGER.info("Hot content changed, reloading resources");
                minecraft.reloadResourcePacks();
            });
        }
    }

    private static void invalidateCreativeTabs() {
        try {
            if (cachedParameters == null) {
                cachedParameters = CreativeModeTabs.class.getDeclaredField("CACHED_PARAMETERS");
                cachedParameters.setAccessible(true);
            }
            cachedParameters.set(null, null);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            AfterburnerLoader.LOGGER.debug("Could not invalidate the creative tab cache", e);
        }
    }

    private static void bakeFluids(final ModelEvent.BakeFluidModels event) {
        ContentRegistration.resolveFluids();
        for (final FluidSlot slot : ContentRegistration.fluidSlots()) {
            if (slot.source() == null || slot.flowing() == null) {
                AfterburnerLoader.LOGGER.error("Fluid slot {} is not registered; it has no model", slot.id());
                continue;
            }
            final FluidSpec spec = slot.spec();
            final Identifier still = ClientFluidExtensions.parse(spec.stillTexture, WATER_STILL);
            final Identifier flowing = ClientFluidExtensions.parse(spec.flowingTexture, WATER_FLOW);
            final Identifier overlay = spec.overlayTexture == null || spec.overlayTexture.isBlank()
                    ? null : ClientFluidExtensions.parse(spec.overlayTexture, null);
            final FluidModel.Unbaked unbaked = new FluidModel.Unbaked(new Material(still), new Material(flowing),
                    overlay == null ? null : new Material(overlay), state -> slot.spec().color);
            final FluidModel model = unbaked.bake(event.materials(), () -> slot.id().toString());
            event.register(slot.source(), model);
            event.register(slot.flowing(), model);
        }
    }

    private record Listed(ContentSlot<?, ?> order, ItemSlot item, String tab) {}

    private static void buildTab(final BuildCreativeModeTabContentsEvent event) {
        final String tab = event.getTabKey().identifier().getPath();
        if (!event.getTabKey().identifier().getNamespace().equals("minecraft")) {
            return;
        }
        for (final Listed listed : listed()) {
            if (listed.tab.equals(tab)) {
                event.accept(new ItemStack(listed.item.item()), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            }
        }
    }

    private static List<Listed> listed() {
        final List<Listed> result = new ArrayList<>();
        for (final BlockSlot slot : ContentRegistration.blockSlots()) {
            if (slot.isBound() && slot.spec().hasItem && slot.item().isBound()) {
                result.add(new Listed(slot, slot.item(), tab(slot.item().spec(), blockTab(slot))));
            }
        }
        for (final ItemSlot slot : ContentRegistration.itemSlots()) {
            if (slot.isBound()) {
                result.add(new Listed(slot, slot, tab(slot.spec(), itemTab(slot.spec()))));
            }
        }
        for (final FluidSlot slot : ContentRegistration.fluidSlots()) {
            if (slot.isBound() && slot.spec().hasBucket && slot.bucket().isBound()) {
                result.add(new Listed(slot, slot.bucket(), tab(slot.bucket().spec(), "tools_and_utilities")));
            }
        }
        result.sort(Comparator.comparing((Listed listed) -> String.valueOf(listed.order.owner()))
                .thenComparing(listed -> String.valueOf(listed.order.hotId())));
        return result;
    }

    private static String tab(final ItemSpec spec, final String fallback) {
        if (spec == null || spec.creativeTab == null || spec.creativeTab.isBlank()) {
            return fallback;
        }
        final String value = spec.creativeTab.trim().toLowerCase(Locale.ROOT);
        return value.startsWith("minecraft:") ? value.substring("minecraft:".length()) : value;
    }

    private static String blockTab(final BlockSlot slot) {
        final BlockKind kind = slot.kind();
        if (kind == BlockKind.PLANT) {
            return "natural_blocks";
        }
        if (kind == BlockKind.MACHINE) {
            return "functional_blocks";
        }
        if (slot.spec().redstonePower >= 0) {
            return "redstone_blocks";
        }
        return "building_blocks";
    }

    private static String itemTab(final ItemSpec spec) {
        if (spec.armor != null) {
            return "combat";
        }
        if (spec.tool != null) {
            final String type = spec.tool.type == null ? "" : spec.tool.type.toLowerCase(Locale.ROOT);
            return type.equals("sword") || type.equals("mace") || type.equals("spear") ? "combat"
                    : "tools_and_utilities";
        }
        if (spec.food != null) {
            return "food_and_drinks";
        }
        return "ingredients";
    }
}
