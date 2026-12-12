package com.afterburner.loader.legacy.runtime;

public abstract class LegacyColorableAgeableListModel<E> extends LegacyAgeableListModel<E> {
    private int color = -1;

    public LegacyColorableAgeableListModel() {
    }

    public void setColor(final int color) {
        this.color = color;
    }

    public int color() {
        return this.color;
    }
}
