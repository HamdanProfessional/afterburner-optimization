package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.renderer.rendertype.RenderType;

public final class LegacyChunkRenderTypeSet implements Iterable<RenderType> {
    private static final LegacyChunkRenderTypeSet NONE = new LegacyChunkRenderTypeSet(List.of());

    private final List<RenderType> types;

    private LegacyChunkRenderTypeSet(final Collection<RenderType> types) {
        this.types = List.copyOf(types);
    }

    public static LegacyChunkRenderTypeSet none() {
        return NONE;
    }

    public static LegacyChunkRenderTypeSet all() {
        return of(LegacyClient.chunkBufferLayers());
    }

    public static LegacyChunkRenderTypeSet of(final RenderType... types) {
        return of(List.of(types));
    }

    public static LegacyChunkRenderTypeSet of(final Collection<RenderType> types) {
        return types.isEmpty() ? NONE : new LegacyChunkRenderTypeSet(new LinkedHashSet<>(types));
    }

    public static LegacyChunkRenderTypeSet union(final LegacyChunkRenderTypeSet... sets) {
        return union(List.of(sets));
    }

    public static LegacyChunkRenderTypeSet union(final Collection<LegacyChunkRenderTypeSet> sets) {
        final Set<RenderType> out = new LinkedHashSet<>();
        for (final LegacyChunkRenderTypeSet set : sets) {
            out.addAll(set.types);
        }
        return of(out);
    }

    public static LegacyChunkRenderTypeSet union(final Iterable<LegacyChunkRenderTypeSet> sets) {
        final Set<RenderType> out = new LinkedHashSet<>();
        for (final LegacyChunkRenderTypeSet set : sets) {
            out.addAll(set.types);
        }
        return of(out);
    }

    public static LegacyChunkRenderTypeSet intersection(final LegacyChunkRenderTypeSet... sets) {
        return intersection(List.of(sets));
    }

    public static LegacyChunkRenderTypeSet intersection(final Collection<LegacyChunkRenderTypeSet> sets) {
        final List<LegacyChunkRenderTypeSet> list = new ArrayList<>(sets);
        if (list.isEmpty()) {
            return NONE;
        }
        final Set<RenderType> out = new LinkedHashSet<>(list.get(0).types);
        for (int i = 1; i < list.size(); i++) {
            out.retainAll(list.get(i).types);
        }
        return of(out);
    }

    public static LegacyChunkRenderTypeSet intersection(final Iterable<LegacyChunkRenderTypeSet> sets) {
        final List<LegacyChunkRenderTypeSet> list = new ArrayList<>();
        sets.forEach(list::add);
        return intersection(list);
    }

    public boolean isEmpty() {
        return types.isEmpty();
    }

    public boolean contains(final RenderType type) {
        return types.contains(type);
    }

    @Override
    public java.util.Iterator<RenderType> iterator() {
        return types.iterator();
    }

    public List<RenderType> asList() {
        return types;
    }

    @Override
    public String toString() {
        return "ChunkRenderTypeSet" + types;
    }
}
