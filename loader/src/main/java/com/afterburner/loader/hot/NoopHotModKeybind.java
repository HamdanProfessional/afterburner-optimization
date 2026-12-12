package com.afterburner.loader.hot;

import com.afterburner.loader.api.HotModKeybind;
import com.afterburner.loader.api.KeybindType;

final class NoopHotModKeybind implements HotModKeybind {
    static final NoopHotModKeybind INSTANCE = new NoopHotModKeybind();

    private NoopHotModKeybind() {}

    @Override
    public String id() {
        return "";
    }

    @Override
    public String modId() {
        return "";
    }

    @Override
    public String actionId() {
        return "";
    }

    @Override
    public String displayName() {
        return "";
    }

    @Override
    public KeybindType type() {
        return KeybindType.KEYBOARD;
    }

    @Override
    public int key() {
        return -1;
    }

    @Override
    public int modifiers() {
        return 0;
    }

    @Override
    public boolean isBound() {
        return false;
    }

    @Override
    public boolean isDown() {
        return false;
    }

    @Override
    public void setBinding(final KeybindType type, final int key, final int modifiers) {}

    @Override
    public void clearBinding() {}

    @Override
    public void resetBinding() {}

    @Override
    public void unregister() {}
}
