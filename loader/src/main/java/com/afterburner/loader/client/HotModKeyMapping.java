package com.afterburner.loader.client;

import com.afterburner.loader.api.KeyModifiers;
import com.afterburner.loader.api.KeybindType;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class HotModKeyMapping extends KeyMapping {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader/Keybinds");

    private final String machineName;
    private ClientKeybind binding;

    HotModKeyMapping(final ClientKeybind binding, final KeyMapping.Category category, final int order) {
        super(binding.machineName(), KeyConflictContext.UNIVERSAL,
                toKeyModifier(binding.defaultModifiers()),
                binding.defaultType() == KeybindType.MOUSE
                        ? InputConstants.Type.MOUSE : InputConstants.Type.KEYBOARD,
                binding.defaultKey(), category, order);
        this.machineName = binding.machineName();
        this.binding = binding;
        applyFromBinding();
        injectTranslation();
    }

    void attach(final ClientKeybind binding) {
        this.binding = binding;
        applyFromBinding();
        injectTranslation();
    }

    void detach() {
        this.binding = null;
        super.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
    }

    void applyFromBinding() {
        if (binding == null) {
            return;
        }
        final InputConstants.Key key;
        if (binding.isBound()) {
            final InputConstants.Type type = binding.type() == KeybindType.MOUSE
                    ? InputConstants.Type.MOUSE : InputConstants.Type.KEYBOARD;
            key = type.getOrCreate(binding.key());
        } else {
            key = InputConstants.UNKNOWN;
        }
        super.setKeyModifierAndCode(toKeyModifier(binding.modifiers()), key);
    }

    @Override
    public void setKey(final InputConstants.Key key) {
        if (binding == null) {
            super.setKey(key);
            return;
        }
        setKeyModifierAndCode(null, key);
    }

    @Override
    public void setKeyModifierAndCode(final KeyModifier modifier, final InputConstants.Key key) {
        if (binding == null) {
            super.setKeyModifierAndCode(modifier, key);
            return;
        }
        if (calledFromOptionsLoad()) {
            LOGGER.debug("Ignoring options.txt key {} for hot keybind {}", key.getName(), machineName);
            return;
        }
        final KeyModifier resolved = modifier != null ? modifier : modifierFromHeldKeys(key);
        super.setKeyModifierAndCode(resolved, key);
        syncToBinding();
    }

    @Override
    public void setToDefault() {
        if (binding == null) {
            super.setToDefault();
            return;
        }
        super.setKeyModifierAndCode(getDefaultKeyModifier(), getDefaultKey());
        syncToBinding();
    }

    void syncToBindingNow() {
        syncToBinding();
    }

    private void syncToBinding() {
        if (binding == null) {
            return;
        }
        final InputConstants.Key key = getKey();
        final int value = key == InputConstants.UNKNOWN ? -1 : key.getValue();
        final KeybindType type = key.getType() == InputConstants.Type.MOUSE
                ? KeybindType.MOUSE : KeybindType.KEYBOARD;
        binding.applyFromMapping(type, value, fromKeyModifier(getKeyModifier()));
    }

    void injectTranslation() {
        if (binding == null) {
            return;
        }
        ClientKeybindManager.setTranslation(machineName, binding.label());
    }

    private static KeyModifier modifierFromHeldKeys(final InputConstants.Key key) {
        if (key == InputConstants.UNKNOWN || KeyModifier.isKeyCodeModifier(key)) {
            return KeyModifier.NONE;
        }
        return toKeyModifier(ClientKeybindManager.heldModifier());
    }

    private static boolean calledFromOptionsLoad() {
        return StackWalker.getInstance().walk(frames -> frames.anyMatch(frame ->
                frame.getClassName().equals("net.minecraft.client.Options")
                        && (frame.getMethodName().equals("load")
                        || frame.getMethodName().startsWith("processOptions"))));
    }

    static KeyModifier toKeyModifier(final int mask) {
        if ((mask & KeyModifiers.CONTROL) != 0) {
            return KeyModifier.CONTROL;
        }
        if ((mask & KeyModifiers.SHIFT) != 0) {
            return KeyModifier.SHIFT;
        }
        if ((mask & KeyModifiers.ALT) != 0) {
            return KeyModifier.ALT;
        }
        return KeyModifier.NONE;
    }

    static int fromKeyModifier(final KeyModifier modifier) {
        if (modifier == null) {
            return KeyModifiers.NONE;
        }
        return switch (modifier) {
            case SHIFT -> KeyModifiers.SHIFT;
            case CONTROL -> KeyModifiers.CONTROL;
            case ALT -> KeyModifiers.ALT;
            default -> KeyModifiers.NONE;
        };
    }
}
