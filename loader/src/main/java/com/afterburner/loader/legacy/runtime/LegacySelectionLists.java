package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.gui.components.AbstractSelectionList;

@SuppressWarnings("rawtypes")
public abstract class LegacySelectionLists extends AbstractSelectionList {
    private LegacySelectionLists() {
        super(null, 0, 0, 0, 0);
    }

    public static AbstractSelectionList.Entry<?> selectionEntry(final AbstractSelectionList<?> list, final int index) {
        return list.children().get(index);
    }
}
