package com.afterburner.loader.pack;

import com.google.gson.JsonObject;

final class PackMeta {
    static final int DATA_FORMAT = 121;
    static final int RESOURCE_FORMAT = 97;

    private PackMeta() {}

    static JsonObject json(final String description, final int format) {
        final JsonObject pack = new JsonObject();
        pack.addProperty("description", description);
        pack.addProperty("min_format", format);
        pack.addProperty("max_format", format);
        final JsonObject root = new JsonObject();
        root.add("pack", pack);
        return root;
    }
}
