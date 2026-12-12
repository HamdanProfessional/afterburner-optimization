package com.afterburner.loader.api;

import java.util.Objects;
import java.util.regex.Pattern;

public final class KeybindDefinition {
    private static final Pattern ACTION_ID = Pattern.compile("^[a-z0-9_.-]{1,64}$");

    private final String actionId;
    private final String displayName;
    private final KeybindType defaultType;
    private final int defaultKey;
    private final int defaultModifiers;
    private final boolean worksInGui;
    private final Runnable onPress;
    private final Runnable onRelease;
    private final Runnable onHeld;

    private KeybindDefinition(final Builder builder) {
        this.actionId = builder.actionId;
        this.displayName = builder.displayName;
        this.defaultType = builder.defaultType;
        this.defaultKey = builder.defaultKey;
        this.defaultModifiers = builder.defaultModifiers & KeyModifiers.ALL;
        this.worksInGui = builder.worksInGui;
        this.onPress = builder.onPress;
        this.onRelease = builder.onRelease;
        this.onHeld = builder.onHeld;
    }

    public static Builder builder(final String actionId, final String displayName) {
        return new Builder(actionId, displayName);
    }

    public static Builder builder(final String actionId, final String displayName,
                                  final int defaultKey) {
        return new Builder(actionId, displayName).defaultKey(defaultKey);
    }

    public String actionId() {
        return actionId;
    }

    public String displayName() {
        return displayName;
    }

    public KeybindType defaultType() {
        return defaultType;
    }

    public int defaultKey() {
        return defaultKey;
    }

    public int defaultModifiers() {
        return defaultModifiers;
    }

    public boolean worksInGui() {
        return worksInGui;
    }

    public Runnable onPress() {
        return onPress;
    }

    public Runnable onRelease() {
        return onRelease;
    }

    public Runnable onHeld() {
        return onHeld;
    }

    public static final class Builder {
        private final String actionId;
        private final String displayName;
        private KeybindType defaultType = KeybindType.KEYBOARD;
        private int defaultKey = -1;
        private int defaultModifiers = KeyModifiers.NONE;
        private boolean worksInGui;
        private Runnable onPress = () -> {};
        private Runnable onRelease = () -> {};
        private Runnable onHeld = () -> {};

        private Builder(final String actionId, final String displayName) {
            this.actionId = Objects.requireNonNull(actionId, "actionId").trim();
            this.displayName = displayName == null || displayName.isBlank()
                    ? this.actionId : displayName.trim();
            if (!ACTION_ID.matcher(this.actionId).matches()) {
                throw new IllegalArgumentException("Invalid keybind action id '" + actionId
                        + "' (expected lowercase letters, digits, '_', '.' or '-')");
            }
        }

        public Builder defaultKey(final int key) {
            this.defaultKey = key;
            return this;
        }

        public Builder defaultType(final KeybindType type) {
            this.defaultType = Objects.requireNonNull(type, "type");
            return this;
        }

        public Builder defaultModifiers(final int modifiers) {
            final int masked = modifiers & KeyModifiers.ALL;
            if (Integer.bitCount(masked) > 1) {
                throw new IllegalArgumentException(
                        "Only one of SHIFT, CONTROL or ALT is supported (Minecraft key mappings hold one modifier)");
            }
            this.defaultModifiers = masked;
            return this;
        }

        public Builder onPress(final Runnable action) {
            this.onPress = Objects.requireNonNull(action, "action");
            return this;
        }

        public Builder onRelease(final Runnable action) {
            this.onRelease = Objects.requireNonNull(action, "action");
            return this;
        }

        public Builder onHeld(final Runnable action) {
            this.onHeld = Objects.requireNonNull(action, "action");
            return this;
        }

        public Builder worksInGui(final boolean worksInGui) {
            this.worksInGui = worksInGui;
            return this;
        }

        public KeybindDefinition build() {
            if (defaultKey < -1) {
                throw new IllegalArgumentException(
                        "defaultKey must be -1 (unbound) or an InputConstants key code");
            }
            return new KeybindDefinition(this);
        }
    }
}
