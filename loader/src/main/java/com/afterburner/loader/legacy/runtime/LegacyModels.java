package com.afterburner.loader.legacy.runtime;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Transformation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;

public final class LegacyModels {
    private static final LegacyBakedModel EMPTY_MODEL = new EmptyModel();
    private static final LegacyBlockRenderDispatcher BLOCK_RENDERER = new LegacyBlockRenderDispatcher();
    private static final Identifier MISSING_MODEL_LOCATION = Identifier.withDefaultNamespace("builtin/missing");
    private static final LegacyModelResourceLocation MISSING_MODEL_VARIANT =
            new LegacyModelResourceLocation(MISSING_MODEL_LOCATION, "missing");
    private static final Map<Material, Identifier> MATERIAL_ATLASES =
            Collections.synchronizedMap(new WeakHashMap<>());

    private LegacyModels() {
    }

    public static LegacyBakedModel emptyModel() {
        return EMPTY_MODEL;
    }

    public static LegacyBakedModel model(final ModelManager manager, final LegacyModelResourceLocation location) {
        return EMPTY_MODEL;
    }

    public static LegacyBakedModel missingModel(final ModelManager manager) {
        return EMPTY_MODEL;
    }

    public static TextureAtlas atlas(final ModelManager manager, final Identifier id) {
        try {
            final Minecraft minecraft = Minecraft.getInstance();
            return minecraft == null || minecraft.getAtlasManager() == null ? null : minecraft.getAtlasManager().getAtlasOrThrow(id);
        } catch (final RuntimeException | LinkageError e) {
            return null;
        }
    }

    public static LegacyBlockModelShaper blockModelShaper(final ModelManager manager) {
        return new LegacyBlockModelShaper(manager);
    }

    public static Map<Identifier, TextureAtlas> vanillaAtlases() {
        final Map<Identifier, TextureAtlas> atlases = new HashMap<>();
        try {
            final Minecraft minecraft = Minecraft.getInstance();
            if (minecraft != null && minecraft.getAtlasManager() != null) {
                minecraft.getAtlasManager().forEach(atlases::put);
            }
        } catch (final RuntimeException | LinkageError e) {
            return Map.of();
        }
        return atlases;
    }

    public static LegacyBlockRenderDispatcher blockRenderer(final Minecraft minecraft) {
        return BLOCK_RENDERER;
    }

    public static Map<LegacyModelResourceLocation, LegacyBakedModel> models(final ModelEvent.ModifyBakingResult event) {
        return new LinkedHashMap<>();
    }

    public static Function<Material, TextureAtlasSprite> textureGetter(final ModelEvent.ModifyBakingResult event) {
        return material -> null;
    }

    public static Map<LegacyModelResourceLocation, LegacyBakedModel> models(final ModelEvent.BakingCompleted event) {
        return new LinkedHashMap<>();
    }

    public static net.minecraft.client.resources.model.UnbakedModel bakeryModel(
            final net.minecraft.client.resources.model.ModelBakery bakery, final Identifier id) {
        return null;
    }

    public static Map<LegacyModelResourceLocation, LegacyBakedModel> bakedTopLevelModels(
            final net.minecraft.client.resources.model.ModelBakery bakery) {
        return new LinkedHashMap<>();
    }

    public static net.minecraft.client.resources.model.UnbakedModel topLevelModel(
            final net.minecraft.client.resources.model.ModelBakery bakery, final LegacyModelResourceLocation location) {
        return null;
    }

    public static void registerModelAndLoadDependencies(final net.minecraft.client.resources.model.ModelBakery bakery,
            final LegacyModelResourceLocation location, final Object model) {
    }

    public static Identifier missingModelLocation() {
        return MISSING_MODEL_LOCATION;
    }

    public static LegacyModelResourceLocation missingModelVariant() {
        return MISSING_MODEL_VARIANT;
    }

    public static Material bannerBase() {
        return new Material(Identifier.withDefaultNamespace("entity/banner_base"));
    }

    public static Material shulkerTexture() {
        return new Material(Identifier.withDefaultNamespace("entity/shulker/shulker"));
    }

    public static Material decoratedPotSide() {
        return new Material(Identifier.withDefaultNamespace("entity/decorated_pot/decorated_pot_side"));
    }

    public static Material enchantingBook() {
        return new Material(Identifier.withDefaultNamespace("entity/enchanting_table_book"));
    }

    public static Material newMaterial(final Identifier atlas, final Identifier texture) {
        final Material material = new Material(texture);
        if (atlas != null) {
            MATERIAL_ATLASES.put(material, atlas);
        }
        return material;
    }

    public static Identifier materialAtlas(final Material material) {
        final Identifier atlas = MATERIAL_ATLASES.get(material);
        return atlas != null ? atlas : TextureAtlas.LOCATION_BLOCKS;
    }

    public static Identifier materialTexture(final Material material) {
        return material == null ? null : material.sprite();
    }

    public static TextureAtlasSprite materialSprite(final Material material) {
        if (material == null) {
            return null;
        }
        final TextureAtlas atlas = atlas(null, materialAtlas(material));
        try {
            return atlas == null ? null : atlas.getSprite(material.sprite());
        } catch (final RuntimeException e) {
            return atlas.missingSprite();
        }
    }

    public static RenderType materialRenderType(final Material material, final Function<Identifier, RenderType> renderTypes) {
        try {
            return material == null || renderTypes == null ? null : renderTypes.apply(material.sprite());
        } catch (final RuntimeException | LinkageError e) {
            return null;
        }
    }

    public static VertexConsumer materialBuffer(final Material material, final LegacyMultiBufferSource buffers,
            final Function<Identifier, RenderType> renderTypes) {
        return LegacyNullVertexConsumer.INSTANCE;
    }

    public static VertexConsumer materialBuffer(final Material material, final LegacyMultiBufferSource buffers,
            final Function<Identifier, RenderType> renderTypes, final boolean sort) {
        return LegacyNullVertexConsumer.INSTANCE;
    }

    public static Comparator<Material> materialComparator() {
        return Comparator.comparing(material -> material.sprite().toString());
    }

    public static Transformation modelRotation(final ModelState state) {
        return state == null ? Transformation.IDENTITY : state.transformation();
    }

    public static boolean modelUvLocked(final ModelState state) {
        return false;
    }

    public static java.util.Collection<?> dependencies(final net.minecraft.client.resources.model.UnbakedModel model) {
        return java.util.List.of();
    }

    public static void resolveParents(final net.minecraft.client.resources.model.UnbakedModel model,
            final Function<Identifier, net.minecraft.client.resources.model.UnbakedModel> parents) {
    }

    public static LegacyBakedModel unbakedBake(final net.minecraft.client.resources.model.UnbakedModel model,
            final net.minecraft.client.resources.model.ModelBaker baker,
            final Function<Material, TextureAtlasSprite> sprites, final ModelState state) {
        return EMPTY_MODEL;
    }

    public static net.minecraft.client.resources.model.ResolvedModel bakerModel(
            final net.minecraft.client.resources.model.ModelBaker baker) {
        return null;
    }

    public static net.minecraft.client.renderer.block.dispatch.BlockStateModelPart bakerMissingPart(
            final net.minecraft.client.resources.model.ModelBaker baker) {
        return null;
    }

    public static net.minecraft.client.resources.model.sprite.MaterialBaker bakerMaterials(
            final net.minecraft.client.resources.model.ModelBaker baker) {
        return null;
    }

    public static net.minecraft.client.resources.model.ModelBaker.Interner bakerInterner(
            final net.minecraft.client.resources.model.ModelBaker baker) {
        return null;
    }

    public static Object bakerCompute(final net.minecraft.client.resources.model.ModelBaker baker,
            final net.minecraft.client.resources.model.ModelBaker.SharedOperationKey<?> key) {
        return null;
    }

    public static void tesselateBlock(final net.minecraft.client.renderer.block.ModelBlockRenderer renderer,
            final BlockAndTintGetter level, final LegacyBakedModel model,
            final BlockState state, final BlockPos pos, final PoseStack pose, final VertexConsumer buffer,
            final boolean checkSides, final RandomSource random, final long seed, final int packedLight) {
    }

    public static void tesselateBlock(final net.minecraft.client.renderer.block.ModelBlockRenderer renderer,
            final BlockAndTintGetter level, final LegacyBakedModel model,
            final BlockState state, final BlockPos pos, final PoseStack pose, final VertexConsumer buffer,
            final boolean checkSides, final RandomSource random, final long seed, final int packedLight,
            final ModelData data, final RenderType type) {
    }

    public static void tesselateWithAO(final net.minecraft.client.renderer.block.ModelBlockRenderer renderer,
            final BlockAndTintGetter level, final LegacyBakedModel model,
            final BlockState state, final BlockPos pos, final PoseStack pose, final VertexConsumer buffer,
            final boolean checkSides, final RandomSource random, final long seed, final int packedLight) {
    }

    public static void tesselateWithAO(final net.minecraft.client.renderer.block.ModelBlockRenderer renderer,
            final BlockAndTintGetter level, final LegacyBakedModel model,
            final BlockState state, final BlockPos pos, final PoseStack pose, final VertexConsumer buffer,
            final boolean checkSides, final RandomSource random, final long seed, final int packedLight,
            final ModelData data, final RenderType type) {
    }

    public static void tesselateWithoutAO(final net.minecraft.client.renderer.block.ModelBlockRenderer renderer,
            final BlockAndTintGetter level, final LegacyBakedModel model,
            final BlockState state, final BlockPos pos, final PoseStack pose, final VertexConsumer buffer,
            final boolean checkSides, final RandomSource random, final long seed, final int packedLight) {
    }

    public static void tesselateWithoutAO(final net.minecraft.client.renderer.block.ModelBlockRenderer renderer,
            final BlockAndTintGetter level, final LegacyBakedModel model,
            final BlockState state, final BlockPos pos, final PoseStack pose, final VertexConsumer buffer,
            final boolean checkSides, final RandomSource random, final long seed, final int packedLight,
            final ModelData data, final RenderType type) {
    }

    public static void renderModel(final net.minecraft.client.renderer.block.ModelBlockRenderer renderer,
            final PoseStack.Pose pose, final VertexConsumer buffer,
            final BlockState state, final LegacyBakedModel model, final float red, final float green, final float blue,
            final int packedLight, final int packedOverlay) {
    }

    public static void renderModel(final net.minecraft.client.renderer.block.ModelBlockRenderer renderer,
            final PoseStack.Pose pose, final VertexConsumer buffer,
            final BlockState state, final LegacyBakedModel model, final float red, final float green, final float blue,
            final int packedLight, final int packedOverlay, final ModelData data,
            final RenderType type) {
    }

    public static void enableCaching() {
    }

    public static void clearCache() {
    }

    private static final class EmptyModel implements LegacyBakedModel {
    }
}
