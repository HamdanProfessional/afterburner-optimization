package com.afterburner.loader.legacy.runtime;

import java.util.Comparator;
import java.util.Map;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;

public final class LegacyBlockModelShaper {
    private final ModelManager modelManager;

    public LegacyBlockModelShaper(final ModelManager modelManager) {
        this.modelManager = modelManager;
    }

    public TextureAtlasSprite getParticleIcon(final BlockState state) {
        final net.minecraft.client.renderer.block.BlockStateModelSet models = modelManager == null ? null : modelManager.getBlockStateModelSet();
        return models == null ? null : models.getParticleMaterial(state).sprite();
    }

    public TextureAtlasSprite getTexture(final BlockState state, final net.minecraft.world.level.Level level,
            final net.minecraft.core.BlockPos pos) {
        final net.minecraft.client.renderer.block.BlockStateModelSet models = modelManager == null ? null : modelManager.getBlockStateModelSet();
        return models == null ? null : models.getParticleMaterial(state).sprite();
    }

    public LegacyBakedModel getBlockModel(final BlockState state) {
        return LegacyModels.emptyModel();
    }

    public ModelManager getModelManager() {
        return modelManager;
    }

    public void replaceCache(final Map<BlockState, LegacyBakedModel> models) {
    }

    public static LegacyModelResourceLocation stateToModelLocation(final BlockState state) {
        return stateToModelLocation(BuiltInRegistries.BLOCK.getKey(state.getBlock()), state);
    }

    public static LegacyModelResourceLocation stateToModelLocation(final Identifier id, final BlockState state) {
        return new LegacyModelResourceLocation(id, statePropertiesToString(state));
    }

    public static String statePropertiesToString(final Map<Property<?>, Comparable<?>> values) {
        final StringBuilder out = new StringBuilder();
        for (final Map.Entry<Property<?>, Comparable<?>> entry : values.entrySet()) {
            append(out, entry.getKey(), entry.getValue());
        }
        return out.toString();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static String statePropertiesToString(final BlockState state) {
        final StringBuilder out = new StringBuilder();
        state.getProperties().stream().sorted(Comparator.comparing(Property::getName))
                .forEach(property -> {
                    if (out.length() > 0) {
                        out.append(',');
                    }
                    out.append(property.getName()).append('=')
                            .append(((Property) property).getName(((StateHolder) state).getValue(property)));
                });
        return out.toString();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void append(final StringBuilder out, final Property<?> property, final Comparable<?> value) {
        if (out.length() > 0) {
            out.append(',');
        }
        out.append(property.getName()).append('=').append(((Property) property).getName((Comparable) value));
    }
}
