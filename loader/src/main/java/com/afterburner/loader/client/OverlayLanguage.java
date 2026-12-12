package com.afterburner.loader.client;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.HashMap;
import java.util.Map;

final class OverlayLanguage extends Language {
    private final Language base;
    private final Map<String, String> overlay;

    OverlayLanguage(final Language base, final Map<String, String> overlay) {
        this.base = base;
        this.overlay = overlay;
    }

    static void install(final Map<String, String> overlay) {
        final Language current = Language.getInstance();
        if (current instanceof OverlayLanguage existing && existing.overlay == overlay) {
            return;
        }
        Language.inject(new OverlayLanguage(current, overlay));
    }

    @Override
    public String getOrDefault(final String key, final String defaultValue) {
        final String value = overlay.get(key);
        return value != null ? value : base.getOrDefault(key, defaultValue);
    }

    @Override
    public boolean has(final String key) {
        return overlay.containsKey(key) || base.has(key);
    }

    @Override
    public boolean isDefaultRightToLeft() {
        return base.isDefaultRightToLeft();
    }

    @Override
    public FormattedCharSequence getVisualOrder(final FormattedText text) {
        return base.getVisualOrder(text);
    }

    @Override
    public Map<String, String> getLanguageData() {
        final Map<String, String> merged = new HashMap<>(base.getLanguageData());
        merged.putAll(overlay);
        return merged;
    }
}
