package com.afterburner.loader.legacy.runtime;

import java.util.List;

import net.minecraft.client.resources.model.UnbakedModel;

public class LegacyElementsModel implements UnbakedModel {
    private final List<?> elements;

    public LegacyElementsModel(final List<?> elements) {
        this.elements = elements;
    }

    public List<?> getElements() {
        return elements;
    }
}
