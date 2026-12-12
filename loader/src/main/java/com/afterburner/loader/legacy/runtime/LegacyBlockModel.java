package com.afterburner.loader.legacy.runtime;

import java.io.Reader;
import java.io.StringReader;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.google.gson.Gson;
import com.mojang.datafixers.util.Either;

import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;

public class LegacyBlockModel implements UnbakedModel {
    public static final String PARTICLE_TEXTURE_REFERENCE = "particle";
    public static final Gson GSON = new Gson();
    public static final FaceBakery FACE_BAKERY = new FaceBakery();

    public String name;
    protected final Map<String, ?> textureMap;
    protected LegacyBlockModel parent;
    protected Identifier parentLocation;
    private final List<?> elements;
    private final UnbakedModel.GuiLight guiLight;
    private final Boolean hasAmbientOcclusion;
    private final ItemTransforms transforms;
    private final List<?> overrides;

    public LegacyBlockModel(final Identifier name, final List<?> elements, final Map<String, ?> textureMap,
            final Boolean hasAmbientOcclusion, final UnbakedModel.GuiLight guiLight, final ItemTransforms transforms,
            final List<?> overrides) {
        this.name = name == null ? "" : name.toString();
        this.elements = elements;
        this.textureMap = textureMap;
        this.hasAmbientOcclusion = hasAmbientOcclusion;
        this.guiLight = guiLight;
        this.transforms = transforms;
        this.overrides = overrides;
        this.parentLocation = null;
    }

    public static LegacyBlockModel fromStream(final Reader reader) {
        return new LegacyBlockModel(null, List.of(), Map.of(), null, null, null, List.of());
    }

    public static LegacyBlockModel fromString(final String text) {
        return fromStream(new StringReader(text));
    }

    public List<?> getElements() {
        return elements;
    }

    public boolean hasAmbientOcclusion() {
        return hasAmbientOcclusion == null || hasAmbientOcclusion;
    }

    public UnbakedModel.GuiLight getGuiLight() {
        return guiLight;
    }

    public boolean isResolved() {
        return parentLocation == null;
    }

    public List<?> getOverrides() {
        return overrides;
    }

    public Collection<Identifier> getDependencies() {
        return List.of();
    }

    public void resolveParents(final Function<Identifier, UnbakedModel> resolver) {
    }

    public LegacyBakedModel bake(final ModelBaker baker, final Function<Material, TextureAtlasSprite> spriteGetter,
            final ModelState state) {
        return null;
    }

    public LegacyBakedModel bake(final ModelBaker baker, final LegacyBlockModel model,
            final Function<Material, TextureAtlasSprite> spriteGetter, final ModelState state, final boolean gui3d) {
        return null;
    }

    public boolean hasTexture(final String reference) {
        return textureMap.containsKey(reference);
    }

    public Material getMaterial(final String reference) {
        return null;
    }

    public Either<Material, String> findTextureEntry(final String reference) {
        return null;
    }

    public LegacyBlockModel getRootModel() {
        return parent == null ? this : parent.getRootModel();
    }

    public ItemTransforms getTransforms() {
        return transforms;
    }

    public ItemTransform getTransform(final ItemDisplayContext context) {
        return transforms == null ? null : transforms.getTransform(context);
    }

    @Override
    public Identifier parent() {
        return parentLocation;
    }

    @Override
    public UnbakedModel.GuiLight guiLight() {
        return guiLight;
    }

    @Override
    public Boolean ambientOcclusion() {
        return hasAmbientOcclusion;
    }

    @Override
    public ItemTransforms transforms() {
        return transforms;
    }

    @Override
    public String toString() {
        return name;
    }

    public static class LoopException extends RuntimeException {
        public LoopException(final String message) {
            super(message);
        }
    }
}
