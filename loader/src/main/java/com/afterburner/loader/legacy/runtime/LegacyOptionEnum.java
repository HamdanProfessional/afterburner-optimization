package com.afterburner.loader.legacy.runtime;

import net.minecraft.network.chat.Component;

public interface LegacyOptionEnum {
    int getId();

    String getKey();

    default Component getCaption() {
        return Component.translatable(this.getKey());
    }
}
