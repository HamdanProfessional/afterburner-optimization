package com.afterburner.loader.legacy.runtime;

import com.afterburner.loader.AfterburnerLoader;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.unsafe.UnsafeHacks;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class LegacyCustomItemModel implements ItemModel {
    public static final String TYPE = "afterburner_legacy:custom_renderer";
    private static final Matrix4fc FROM_CORNER = new Matrix4f().translation(-0.5F, -0.5F, -0.5F);
    private static final Vector3fc[] BLOCK = {new Vector3f(0, 0, 0), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1),
            new Vector3f(1, 1, 0), new Vector3f(1, 0, 1), new Vector3f(0, 1, 1), new Vector3f(1, 1, 1)};
    private static final Set<Item> FAILED = ConcurrentHashMap.newKeySet();

    private final ModelRenderProperties properties;
    private final Matrix4fc transformation;

    private LegacyCustomItemModel(final ModelRenderProperties properties, final Matrix4fc transformation) {
        this.properties = properties;
        this.transformation = transformation;
    }

    @SuppressWarnings("unchecked")
    public static void register() {
        try {
            final java.lang.reflect.Field field = net.minecraft.client.renderer.item.ItemModels.class.getDeclaredField("ID_MAPPER");
            UnsafeHacks.setAccessible(field);
            ((net.minecraft.util.ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ItemModel.Unbaked>>) field.get(null))
                    .put(Identifier.parse(TYPE), Unbaked.MAP_CODEC);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            AfterburnerLoader.LOGGER.warn("Could not add the item model type of 1.21 custom item renderers", e);
        }
    }

    @Override
    public void update(final ItemStackRenderState state, final ItemStack stack, final ItemModelResolver resolver,
            final ItemDisplayContext context, final @Nullable ClientLevel level, final @Nullable ItemOwner owner, final int seed) {
        state.appendModelIdentityElement(this);
        state.setAnimated();
        final ItemStackRenderState.LayerRenderState layer = state.newLayer();
        if (stack.hasFoil()) {
            layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
        }
        layer.setExtents(() -> BLOCK);
        layer.setLocalTransform(this.transformation);
        layer.setupSpecialModel(RENDERER, new Drawn(stack.copy(), context));
        this.properties.applyToLayer(layer, context);
    }

    private record Drawn(ItemStack stack, ItemDisplayContext context) {
    }

    private static final SpecialModelRenderer<Drawn> RENDERER = new SpecialModelRenderer<>() {
        @Override
        public void submit(final @Nullable Drawn drawn, final PoseStack pose, final SubmitNodeCollector collector, final int light,
                final int overlay, final boolean foil, final int outlineColor) {
            if (drawn == null) {
                return;
            }
            final LegacyBlockEntityWithoutLevelRenderer renderer = LegacyGuiHooks3.customRenderer(IClientItemExtensions.of(drawn.stack()));
            final LegacyRecordingBufferSource source = new LegacyRecordingBufferSource(collector);
            try {
                renderer.renderByItem(drawn.stack(), drawn.context(), pose, source, light, overlay);
            } catch (final RuntimeException | LinkageError e) {
                if (FAILED.add(drawn.stack().getItem())) {
                    AfterburnerLoader.LOGGER.warn("The 1.21 renderer of {} failed; it is drawn as far as it got",
                            drawn.stack().getItem(), e);
                }
            }
            source.submitTo(collector);
        }

        @Override
        public void getExtents(final Consumer<Vector3fc> output) {
            for (final Vector3fc corner : BLOCK) {
                output.accept(corner);
            }
        }

        @Override
        public @Nullable Drawn extractArgument(final ItemStack stack) {
            return null;
        }
    };

    public record Unbaked(Identifier base) implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Identifier.CODEC.fieldOf("base").forGetter(Unbaked::base)).apply(instance, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public void resolveDependencies(final ResolvableModel.Resolver resolver) {
            resolver.markDependency(this.base);
        }

        @Override
        public ItemModel bake(final ItemModel.BakingContext context, final Matrix4fc transformation) {
            final ModelBaker baker = context.blockModelBaker();
            final ResolvedModel model = baker.getModel(this.base);
            return new LegacyCustomItemModel(ModelRenderProperties.fromResolvedModel(baker, model, model.getTopTextureSlots()),
                    new Matrix4f(transformation).mul(FROM_CORNER));
        }
    }
}
