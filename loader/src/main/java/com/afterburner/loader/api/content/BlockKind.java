package com.afterburner.loader.api.content;

import java.util.Locale;

public enum BlockKind {
    CUBE("cube"),
    HORIZONTAL("horizontal"),
    DIRECTIONAL("directional"),
    PILLAR("pillar"),
    SLAB("slab"),
    STAIRS("stairs"),
    PLANT("plant"),
    MACHINE("machine");

    private final String id;

    BlockKind(final String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static BlockKind byId(final String id) {
        if (id != null) {
            final String key = id.trim().toLowerCase(Locale.ROOT);
            for (final BlockKind kind : values()) {
                if (kind.id.equals(key)) {
                    return kind;
                }
            }
        }
        return CUBE;
    }
}
