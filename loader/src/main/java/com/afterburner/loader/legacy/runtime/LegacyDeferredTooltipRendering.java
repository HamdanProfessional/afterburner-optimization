package com.afterburner.loader.legacy.runtime;

import java.util.List;

import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.util.FormattedCharSequence;

public final class LegacyDeferredTooltipRendering {
    private final List<FormattedCharSequence> tooltip;
    private final ClientTooltipPositioner positioner;

    public LegacyDeferredTooltipRendering(final List<FormattedCharSequence> tooltip,
            final ClientTooltipPositioner positioner) {
        this.tooltip = tooltip;
        this.positioner = positioner;
    }

    public List<FormattedCharSequence> tooltip() {
        return this.tooltip;
    }

    public ClientTooltipPositioner positioner() {
        return this.positioner;
    }
}
