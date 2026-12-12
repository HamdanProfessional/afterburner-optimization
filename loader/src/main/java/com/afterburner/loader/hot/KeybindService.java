package com.afterburner.loader.hot;

import com.afterburner.loader.api.HotModKeybind;
import com.afterburner.loader.api.KeybindDefinition;

public interface KeybindService {
    HotModKeybind register(String modId, KeybindDefinition definition);

    void unregister(String modId, String actionId);

    void unregisterMod(String modId);

    void releaseAll();
}
