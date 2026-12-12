package com.afterburner.loader.api;

public interface HotModKeybind {
    String id();

    String modId();

    String actionId();

    String displayName();

    KeybindType type();

    int key();

    int modifiers();

    boolean isBound();

    boolean isDown();

    void setBinding(KeybindType type, int key, int modifiers);

    void clearBinding();

    void resetBinding();

    void unregister();
}
