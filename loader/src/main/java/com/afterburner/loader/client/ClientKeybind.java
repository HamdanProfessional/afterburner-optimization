package com.afterburner.loader.client;

import com.afterburner.loader.api.HotModKeybind;
import com.afterburner.loader.api.KeyModifiers;
import com.afterburner.loader.api.KeybindDefinition;
import com.afterburner.loader.api.KeybindType;
import com.afterburner.loader.content.HotCalls;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.Objects;

final class ClientKeybind implements HotModKeybind {
    private final ClientKeybindManager manager;
    private final KeybindStorage storage;
    private final String modId;
    private final String actionId;
    private final String displayName;
    private final KeybindType defaultType;
    private final int defaultKey;
    private final int defaultModifiers;
    private final boolean worksInGui;
    private final Runnable onPress;
    private final Runnable onRelease;
    private final Runnable onHeld;

    private KeybindType type;
    private int key;
    private int modifiers;
    private boolean down;

    ClientKeybind(final ClientKeybindManager manager, final KeybindStorage storage,
                  final String modId, final KeybindDefinition definition) {
        this.manager = manager;
        this.storage = storage;
        this.modId = modId;
        this.actionId = definition.actionId();
        this.displayName = definition.displayName();
        this.defaultType = definition.defaultType();
        this.defaultKey = definition.defaultKey();
        this.defaultModifiers = definition.defaultModifiers();
        this.worksInGui = definition.worksInGui();
        this.onPress = definition.onPress();
        this.onRelease = definition.onRelease();
        this.onHeld = definition.onHeld();

        final KeybindStorage.Stored stored = storage.get(id());
        if (stored != null) {
            this.type = stored.type();
            this.key = stored.key();
            this.modifiers = firstModifier(stored.modifiers());
        } else {
            this.type = defaultType;
            this.key = defaultKey;
            this.modifiers = defaultModifiers;
        }
    }

    @Override
    public String id() {
        return modId + ":" + actionId;
    }

    String machineName() {
        return "afterburner." + modId + "." + actionId;
    }

    String label() {
        return modId + ": " + displayName;
    }

    @Override
    public String modId() {
        return modId;
    }

    @Override
    public String actionId() {
        return actionId;
    }

    @Override
    public String displayName() {
        return displayName;
    }

    KeybindType defaultType() {
        return defaultType;
    }

    int defaultKey() {
        return defaultKey;
    }

    int defaultModifiers() {
        return defaultModifiers;
    }

    @Override
    public KeybindType type() {
        return type;
    }

    @Override
    public int key() {
        return key;
    }

    @Override
    public int modifiers() {
        return modifiers;
    }

    @Override
    public boolean isBound() {
        return key >= 0;
    }

    @Override
    public boolean isDown() {
        return down;
    }

    @Override
    public void setBinding(final KeybindType type, final int key, final int modifiers) {
        apply(type, key, modifiers);
        manager.onBindingChanged(this);
    }

    void applyFromMapping(final KeybindType type, final int key, final int modifiers) {
        apply(type, key, modifiers);
    }

    private void apply(final KeybindType type, final int key, final int modifiers) {
        this.type = Objects.requireNonNull(type, "type");
        this.key = key < -1 ? -1 : key;
        this.modifiers = singleModifier(modifiers);
        if (this.type == defaultType && this.key == defaultKey && this.modifiers == firstModifier(defaultModifiers)) {
            storage.remove(id());
        } else {
            storage.put(id(), this.type, this.key, this.modifiers);
        }
        resetState();
    }

    @Override
    public void clearBinding() {
        setBinding(KeybindType.KEYBOARD, -1, KeyModifiers.NONE);
    }

    @Override
    public void resetBinding() {
        setBinding(defaultType, defaultKey, defaultModifiers);
    }

    @Override
    public void unregister() {
        manager.unregister(this);
    }

    void update(final boolean windowActive, final boolean guiOpen, final boolean blocked,
                final int currentModifiers) {
        final boolean allowed = windowActive && !blocked && (worksInGui || !guiOpen) && isBound();
        final boolean now = allowed && physicallyDown() && modifiersMatch(currentModifiers);
        final boolean wasDown = down;
        down = now;

        if (now && !wasDown) {
            run(onPress, "onPress");
        }
        if (now) {
            run(onHeld, "onHeld");
        }
        if (!now && wasDown) {
            run(onRelease, "onRelease");
        }
    }

    void releaseNow() {
        final boolean wasDown = down;
        down = false;
        if (wasDown) {
            run(onRelease, "onRelease");
        }
    }

    private void resetState() {
        down = false;
    }

    private boolean physicallyDown() {
        if (key < 0) {
            return false;
        }
        if (type == KeybindType.MOUSE) {
            return manager.isMouseDown(key);
        }
        return InputConstants.isKeyDown(key);
    }

    private boolean modifiersMatch(final int current) {
        final int self = selfModifier(key, type);
        return (modifiers & ~self) == (current & ~self);
    }

    static int selfModifier(final int key, final KeybindType type) {
        if (type != KeybindType.KEYBOARD) {
            return 0;
        }
        return switch (key) {
            case InputConstants.KEY_LSHIFT, InputConstants.KEY_RSHIFT -> KeyModifiers.SHIFT;
            case InputConstants.KEY_LCONTROL, InputConstants.KEY_RCONTROL -> KeyModifiers.CONTROL;
            case InputConstants.KEY_LALT, InputConstants.KEY_RALT -> KeyModifiers.ALT;
            default -> 0;
        };
    }

    private static int singleModifier(final int modifiers) {
        final int masked = modifiers & KeyModifiers.ALL;
        if (Integer.bitCount(masked) > 1) {
            throw new IllegalArgumentException(
                    "Only one of SHIFT, CONTROL or ALT is supported per keybind");
        }
        return masked;
    }

    private static int firstModifier(final int modifiers) {
        final int masked = modifiers & KeyModifiers.ALL;
        return Integer.bitCount(masked) <= 1 ? masked : Integer.lowestOneBit(masked);
    }

    private void run(final Runnable action, final String phase) {
        try {
            action.run();
        } catch (final Throwable t) {
            HotCalls.reportHook(modId, "keybind " + actionId + " " + phase, t);
        }
    }
}
