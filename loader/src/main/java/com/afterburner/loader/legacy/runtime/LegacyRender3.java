package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationFrame;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LegacyRender3 {
    private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner/Legacy");
    private static final Map<Object, ModelState> MODEL_STATES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final HumanoidModel.ArmPose DEFAULT_POSE = HumanoidModel.ArmPose.EMPTY;
    private static final Vec3 WHITE = new Vec3(1.0F, 1.0F, 1.0F);

    private LegacyRender3() {
    }

    private static final class ModelState {
        private boolean crouching;
        private boolean young;
        private boolean riding;
        private boolean scaleHead;
        private float attackTime;
        private float swimAmount;
        private float babyBodyScale = 2.0F;
        private float babyHeadScale = 2.0F;
        private float babyYHeadOffset = 5.0F;
        private float babyZHeadOffset = 2.0F;
        private float bodyYOffset = 24.0F;
        private HumanoidModel.ArmPose leftArmPose = DEFAULT_POSE;
        private HumanoidModel.ArmPose rightArmPose = DEFAULT_POSE;
        private ModelPart cloak;
        private ModelPart ear;
    }

    private static ModelState state(final Object model) {
        return MODEL_STATES.computeIfAbsent(model, unused -> new ModelState());
    }

    public static boolean crouching(final Object model) {
        return state(model).crouching;
    }

    public static void setCrouching(final Object model, final boolean value) {
        state(model).crouching = value;
    }

    public static boolean young(final Object model) {
        return state(model).young;
    }

    public static void setYoung(final Object model, final boolean value) {
        state(model).young = value;
    }

    public static boolean riding(final Object model) {
        return state(model).riding;
    }

    public static void setRiding(final Object model, final boolean value) {
        state(model).riding = value;
    }

    public static float attackTime(final Object model) {
        return state(model).attackTime;
    }

    public static void setAttackTime(final Object model, final float value) {
        state(model).attackTime = value;
    }

    public static float swimAmount(final Object model) {
        return state(model).swimAmount;
    }

    public static void setSwimAmount(final Object model, final float value) {
        state(model).swimAmount = value;
    }

    public static boolean scaleHead(final Object model) {
        return state(model).scaleHead;
    }

    public static float babyBodyScale(final Object model) {
        return state(model).babyBodyScale;
    }

    public static float babyHeadScale(final Object model) {
        return state(model).babyHeadScale;
    }

    public static float babyYHeadOffset(final Object model) {
        return state(model).babyYHeadOffset;
    }

    public static float babyZHeadOffset(final Object model) {
        return state(model).babyZHeadOffset;
    }

    public static float bodyYOffset(final Object model) {
        return state(model).bodyYOffset;
    }

    public static HumanoidModel.ArmPose leftArmPose(final Object model) {
        return state(model).leftArmPose;
    }

    public static void setLeftArmPose(final Object model, final HumanoidModel.ArmPose pose) {
        state(model).leftArmPose = pose == null ? DEFAULT_POSE : pose;
    }

    public static HumanoidModel.ArmPose rightArmPose(final Object model) {
        return state(model).rightArmPose;
    }

    public static void setRightArmPose(final Object model, final HumanoidModel.ArmPose pose) {
        state(model).rightArmPose = pose == null ? DEFAULT_POSE : pose;
    }

    public static ModelPart cloak(final Object model) {
        final ModelState state = state(model);
        if (state.cloak == null) {
            state.cloak = emptyPart();
        }
        return state.cloak;
    }

    public static ModelPart ear(final Object model) {
        final ModelState state = state(model);
        if (state.ear == null) {
            state.ear = emptyPart();
        }
        return state.ear;
    }

    private static ModelPart emptyPart() {
        return new ModelPart(List.of(), Map.of());
    }

    public static void renderToBuffer(final Model<?> model, final PoseStack pose, final VertexConsumer consumer,
            final int light, final int overlay) {
        try {
            model.renderToBuffer(pose, consumer, light, overlay, -1);
        } catch (final RuntimeException | LinkageError e) {
            failed("renderToBuffer", e);
        }
    }

    public static void copyPropertiesTo(final HumanoidModel<?> self, final HumanoidModel<?> target) {
        try {
            final ModelState from = state(self);
            final ModelState to = state(target);
            to.crouching = from.crouching;
            to.young = from.young;
            to.riding = from.riding;
            to.scaleHead = from.scaleHead;
            to.attackTime = from.attackTime;
            to.swimAmount = from.swimAmount;
            to.babyBodyScale = from.babyBodyScale;
            to.babyHeadScale = from.babyHeadScale;
            to.babyYHeadOffset = from.babyYHeadOffset;
            to.babyZHeadOffset = from.babyZHeadOffset;
            to.bodyYOffset = from.bodyYOffset;
            to.leftArmPose = from.leftArmPose;
            to.rightArmPose = from.rightArmPose;
            copyPart(self.head, target.head);
            copyPart(self.hat, target.hat);
            copyPart(self.body, target.body);
            copyPart(self.rightArm, target.rightArm);
            copyPart(self.leftArm, target.leftArm);
            copyPart(self.rightLeg, target.rightLeg);
            copyPart(self.leftLeg, target.leftLeg);
        } catch (final RuntimeException | LinkageError e) {
            failed("copyPropertiesTo", e);
        }
    }

    public static void copyEntityProperties(final Model self, final EntityModel<?> target) {
        final ModelState from = state(self);
        final ModelState to = state(target);
        to.attackTime = from.attackTime;
        to.riding = from.riding;
        to.young = from.young;
    }

    public static void copyPart(final ModelPart target, final ModelPart source) {
        if (target == null || source == null) {
            return;
        }
        target.xScale = source.xScale;
        target.yScale = source.yScale;
        target.zScale = source.zScale;
        target.xRot = source.xRot;
        target.yRot = source.yRot;
        target.zRot = source.zRot;
        target.x = source.x;
        target.y = source.y;
        target.z = source.z;
    }

    public static void copyFrom(final ModelPart self, final ModelPart source) {
        copyPart(self, source);
    }

    public static Stream<ModelPart> getAllParts(final ModelPart part) {
        return part.getAllParts().stream();
    }

    public static void prepareMobModel(final Model self, final Entity entity, final float limbSwing,
            final float limbSwingAmount, final float partialTick) {
        if (entity == null) {
            return;
        }
        try {
            final ModelState state = state(self);
            state.riding = entity.isPassenger();
            state.young = entity instanceof final LivingEntity living && living.isBaby();
        } catch (final RuntimeException | LinkageError e) {
            failed("prepareMobModel", e);
        }
    }

    public static void prepareHumanoidModel(final HumanoidModel<?> self, final LivingEntity entity, final float limbSwing,
            final float limbSwingAmount, final float partialTick) {
        prepareMobModel(self, entity, limbSwing, limbSwingAmount, partialTick);
    }

    public static void setupAttackAnimation(final HumanoidModel<?> self, final LivingEntity entity, final float ageInTicks) {
        if (entity == null) {
            return;
        }
        state(self).attackTime = 0.0F;
    }

    public static void setAllVisible(final HumanoidModel<?> self, final boolean visible) {
        setVisible(self.head, visible);
        setVisible(self.hat, visible);
        setVisible(self.body, visible);
        setVisible(self.rightArm, visible);
        setVisible(self.leftArm, visible);
        setVisible(self.rightLeg, visible);
        setVisible(self.leftLeg, visible);
    }

    private static void setVisible(final ModelPart part, final boolean visible) {
        if (part != null) {
            part.visible = visible;
        }
    }

    public static void renderEntityToBuffer(final EntityModel<?> model, final PoseStack pose, final VertexConsumer consumer,
            final int light, final int overlay) {
        renderToBuffer(model, pose, consumer, light, overlay);
    }

    public static ModelPart emptyRoot() {
        return emptyPart();
    }

    public static RenderType cutoutBlockSheet() {
        return RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS);
    }

    public static RenderType solidBlockSheet() {
        return RenderTypes.entitySolid(TextureAtlas.LOCATION_BLOCKS);
    }

    public static RenderType translucentCullBlockSheet() {
        return RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS);
    }

    public static RenderType armorTrimsSheet(final boolean decal) {
        return RenderTypes.armorTrim(ARMOR_TRIMS_SHEET, decal);
    }

    public static Identifier armorTrimsSheetId() {
        return Identifier.withDefaultNamespace("textures/atlas/armor_trims.png");
    }

    public static Identifier signSheetId() {
        return Identifier.withDefaultNamespace("textures/atlas/signs.png");
    }

    private static final Identifier SIGN_SHEET = Identifier.withDefaultNamespace("textures/atlas/signs.png");
    private static final Identifier BED_SHEET = Identifier.withDefaultNamespace("textures/atlas/beds.png");
    private static final Identifier ARMOR_TRIMS_SHEET = Identifier.withDefaultNamespace("textures/atlas/armor_trims.png");

    public static RenderType signSheet() {
        return RenderTypes.entityCutout(SIGN_SHEET, false);
    }

    public static RenderType hangingSignSheet() {
        return signSheet();
    }

    public static RenderType bedSheet() {
        return RenderTypes.entitySolid(BED_SHEET);
    }

    public static RenderType chestSheet() {
        return RenderTypes.entityCutout(net.minecraft.client.renderer.Sheets.CHEST_SHEET);
    }

    public static RenderType shulkerBoxSheet() {
        return RenderTypes.entityCutout(net.minecraft.client.renderer.Sheets.SHULKER_SHEET, false);
    }

    public static RenderType bannerSheet() {
        return RenderTypes.entityCutout(net.minecraft.client.renderer.Sheets.BANNER_SHEET, false);
    }

    public static void addWoodType(final net.minecraft.world.level.block.state.properties.WoodType woodType) {
    }

    public static net.minecraft.client.resources.model.sprite.Material decoratedPotMaterial(final Object pattern) {
        if (pattern == null) {
            return null;
        }
        try {
            final net.minecraft.client.resources.model.sprite.SpriteId sprite =
                    net.minecraft.client.renderer.Sheets.DECORATED_POT_MAPPER.apply(
                            ((net.minecraft.resources.ResourceKey<?>) pattern).identifier());
            return LegacyModels.newMaterial(sprite.atlasLocation(), sprite.texture());
        } catch (final RuntimeException | LinkageError e) {
            failed("decoratedPotMaterial", e);
            return null;
        }
    }

    public static net.minecraft.client.resources.model.sprite.Material bannerMaterial(final Object pattern) {
        try {
            @SuppressWarnings("unchecked")
            final net.minecraft.core.Holder<net.minecraft.world.level.block.entity.BannerPattern> holder =
                    (net.minecraft.core.Holder<net.minecraft.world.level.block.entity.BannerPattern>) pattern;
            final net.minecraft.client.resources.model.sprite.SpriteId sprite =
                    net.minecraft.client.renderer.Sheets.getBannerSprite(holder);
            return LegacyModels.newMaterial(sprite.atlasLocation(), sprite.texture());
        } catch (final RuntimeException | LinkageError e) {
            failed("bannerMaterial", e);
            return null;
        }
    }

    public static float uvShrinkRatio(final TextureAtlasSprite sprite) {
        try {
            final int width = sprite.contents().width();
            final int height = sprite.contents().height();
            final float u = sprite.getU1() - sprite.getU0();
            final float v = sprite.getV1() - sprite.getV0();
            final float horizontal = u == 0.0F ? 1.0F : width / u;
            final float vertical = v == 0.0F ? 1.0F : height / v;
            final float size = Math.max(vertical, horizontal);
            return size == 0.0F ? 1.0F : 4.0F / size;
        } catch (final RuntimeException | LinkageError e) {
            failed("uvShrinkRatio", e);
            return 0.0F;
        }
    }

    public static IntStream uniqueFrames(final SpriteContents contents) {
        try {
            return contents.getUniqueFrames().intStream();
        } catch (final RuntimeException | LinkageError e) {
            failed("getUniqueFrames", e);
            return IntStream.empty();
        }
    }

    public static ResourceMetadata spriteMetadata(final SpriteContents contents) {
        return ResourceMetadata.EMPTY;
    }

    public static SpriteContents newSpriteContents(final Identifier name, final FrameSize size, final NativeImage image,
            final ResourceMetadata metadata) {
        final ResourceMetadata source = metadata == null ? ResourceMetadata.EMPTY : metadata;
        try {
            return new SpriteContents(name, size, image,
                    source.getSection(AnimationMetadataSection.TYPE), List.of(),
                    source.getSection(TextureMetadataSection.TYPE));
        } catch (final RuntimeException | LinkageError e) {
            failed("newSpriteContents", e);
            return new SpriteContents(name, size, image);
        }
    }

    private static LegacyDynamicTexture missingTexture;

    public static synchronized LegacyDynamicTexture missingTexture() {
        if (missingTexture == null) {
            try {
                missingTexture = new LegacyDynamicTexture(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.generateMissingImage());
            } catch (final RuntimeException | LinkageError e) {
                failed("missingTexture", e);
            }
        }
        return missingTexture;
    }

    public static int pixelArgb(final TextureAtlasSprite sprite, final int frame, final int x, final int y) {
        return sprite.getPixelRGBA(frame, x, y);
    }

    public static AnimationMetadataSection emptyAnimation() {
        return new AnimationMetadataSection(Optional.empty(), Optional.empty(), Optional.empty(), 1, false);
    }

    public static MetadataSectionType<AnimationMetadataSection> animationType() {
        return AnimationMetadataSection.TYPE;
    }

    public static AnimationMetadataSection newAnimation(final List<AnimationFrame> frames, final int frameWidth,
            final int frameHeight, final int defaultFrameTime, final boolean interpolated) {
        return new AnimationMetadataSection(Optional.ofNullable(frames),
                frameWidth < 0 ? Optional.empty() : Optional.of(frameWidth),
                frameHeight < 0 ? Optional.empty() : Optional.of(frameHeight), defaultFrameTime, interpolated);
    }

    public static int defaultFrameTime(final AnimationMetadataSection section) {
        return section.defaultFrameTime();
    }

    public static boolean interpolatedFrames(final AnimationMetadataSection section) {
        return section.interpolatedFrames();
    }

    public static List<AnimationFrame> frames(final AnimationMetadataSection section) {
        return section.frames().orElse(List.of());
    }

    public static int frameWidth(final AnimationMetadataSection section) {
        return section.frameWidth().orElse(-1);
    }

    public static int frameHeight(final AnimationMetadataSection section) {
        return section.frameHeight().orElse(-1);
    }

    public static void forEachFrame(final AnimationMetadataSection section, final LegacyAnimationFrameOutput output) {
        if (output == null) {
            return;
        }
        try {
            for (final AnimationFrame frame : section.frames().orElse(List.of())) {
                output.accept(frame.index(), frame.timeOr(section.defaultFrameTime()));
            }
        } catch (final RuntimeException | LinkageError e) {
            failed("forEachFrame", e);
        }
    }

    public static byte[] asByteArray(final NativeImage image) {
        final java.nio.ByteBuffer buffer = image.getPixelBytes();
        final byte[] bytes = new byte[buffer.remaining()];
        buffer.duplicate().get(bytes);
        return bytes;
    }

    public static int[] pixelsRgba(final NativeImage image) {
        return image.getPixels();
    }

    public static void flipY(final NativeImage image) {
    }

    public static void blendPixel(final NativeImage image, final int x, final int y, final int color) {
        try {
            final int source = image.getPixel(x, y);
            final int alpha = color >>> 24;
            if (alpha == 0) {
                return;
            }
            if (alpha == 255) {
                image.setPixel(x, y, color);
                return;
            }
            final int inverse = 255 - alpha;
            final int red = (((color >> 16) & 0xFF) * alpha + ((source >> 16) & 0xFF) * inverse) / 255;
            final int green = (((color >> 8) & 0xFF) * alpha + ((source >> 8) & 0xFF) * inverse) / 255;
            final int blue = ((color & 0xFF) * alpha + (source & 0xFF) * inverse) / 255;
            final int outAlpha = Math.min(255, alpha + ((source >>> 24) & 0xFF) * inverse / 255);
            image.setPixel(x, y, (outAlpha << 24) | (red << 16) | (green << 8) | blue);
        } catch (final RuntimeException | LinkageError e) {
            failed("blendPixel", e);
        }
    }

    public static void downloadTexture(final NativeImage image, final int mipLevel, final boolean transparent) {
    }

    public static void upload(final NativeImage image, final int x, final int y, final int mipLevel, final boolean transparent) {
    }

    public static void upload(final NativeImage image, final int x, final int y, final int width, final int height,
            final int offsetX, final int offsetY, final int mipLevel, final boolean transparent, final boolean blit) {
    }

    public static void upload(final NativeImage image, final int x, final int y, final int width, final int height,
            final int offsetX, final int offsetY, final int mipLevel, final boolean transparent, final boolean flipX,
            final boolean flipY, final boolean blit) {
    }

    public static void putBulkData(final VertexConsumer consumer, final PoseStack.Pose pose,
            final net.minecraft.client.resources.model.geometry.BakedQuad quad, final float red, final float green,
            final float blue, final float alpha, final int light, final int overlay) {
        putBulkData(consumer, pose, quad, red, green, blue, alpha, light, overlay, true);
    }

    public static void putBulkData(final VertexConsumer consumer, final PoseStack.Pose pose,
            final net.minecraft.client.resources.model.geometry.BakedQuad quad, final float red, final float green,
            final float blue, final float alpha, final int light, final int overlay, final boolean readExisting) {
        if (quad == null) {
            return;
        }
        try {
            final QuadInstance instance = new QuadInstance();
            instance.setColor(pack(red, green, blue, alpha));
            instance.setLightCoords(light);
            instance.setOverlayCoords(overlay);
            consumer.putBakedQuad(pose, quad, instance);
        } catch (final RuntimeException | LinkageError e) {
            failed("putBulkData", e);
        }
    }

    private static int pack(final float red, final float green, final float blue, final float alpha) {
        final int r = (int) (Math.max(0.0F, Math.min(1.0F, red)) * 255.0F);
        final int g = (int) (Math.max(0.0F, Math.min(1.0F, green)) * 255.0F);
        final int b = (int) (Math.max(0.0F, Math.min(1.0F, blue)) * 255.0F);
        final int a = (int) (Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static net.minecraft.client.renderer.PostChain newPostChain(
            final net.minecraft.client.renderer.texture.TextureManager textures,
            final net.minecraft.server.packs.resources.ResourceProvider resources,
            final com.mojang.blaze3d.pipeline.RenderTarget target, final Identifier name) {
        return null;
    }

    public static void postProcess(final net.minecraft.client.renderer.PostChain chain, final float time) {
    }

    public static void postResize(final net.minecraft.client.renderer.PostChain chain, final int width, final int height) {
    }

    public static String postName(final net.minecraft.client.renderer.PostChain chain) {
        return chain == null ? "" : String.valueOf(chain.id());
    }

    public static com.mojang.blaze3d.pipeline.RenderTarget postTempTarget(final net.minecraft.client.renderer.PostChain chain,
            final String name) {
        return null;
    }

    public static void postUniform(final net.minecraft.client.renderer.PostChain chain, final String name, final float value) {
    }

    public static Map<?, ?> postCustomTargets(final net.minecraft.client.renderer.PostChain chain) {
        return Collections.emptyMap();
    }

    public static List<?> postFullSizedTargets(final net.minecraft.client.renderer.PostChain chain) {
        return Collections.emptyList();
    }

    public static float postLastStamp(final net.minecraft.client.renderer.PostChain chain) {
        return 0.0F;
    }

    public static com.mojang.blaze3d.pipeline.RenderTarget postScreenTarget(final net.minecraft.client.renderer.PostChain chain) {
        return null;
    }

    public static float postTime(final net.minecraft.client.renderer.PostChain chain) {
        return 0.0F;
    }

    public static String renderTargetLabel() {
        return "legacy";
    }

    public static com.mojang.renderpearl.api.GpuFormat renderTargetColor() {
        return com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM;
    }

    public static boolean renderTargetDepthBack(final com.mojang.renderpearl.api.GpuFormat format) {
        return format != null;
    }

    public static com.mojang.renderpearl.api.GpuFormat renderTargetDepth(final boolean useDepth) {
        return useDepth ? com.mojang.renderpearl.api.GpuFormat.D32_FLOAT : null;
    }

    private static EntityRenderState extract(final Entity entity, final float partialTick) {
        try {
            final Minecraft minecraft = Minecraft.getInstance();
            if (minecraft == null) {
                return null;
            }
            return minecraft.getEntityRenderDispatcher().extractEntity(entity, partialTick);
        } catch (final RuntimeException | LinkageError e) {
            failed("extractRenderState", e);
            return null;
        }
    }

    public static Vec3 getRenderOffset(final EntityRenderer<?, ?> renderer, final Entity entity, final float partialTick) {
        try {
            final EntityRenderState state = extract(entity, partialTick);
            return state == null ? Vec3.ZERO : ((EntityRenderer) renderer).getRenderOffset(state);
        } catch (final RuntimeException | LinkageError e) {
            failed("getRenderOffset", e);
            return Vec3.ZERO;
        }
    }

    public static boolean shouldRender(final EntityRenderer<?, ?> renderer, final Entity entity,
            final net.minecraft.client.renderer.culling.Frustum frustum, final double x, final double y, final double z) {
        try {
            return ((EntityRenderer) renderer).shouldRender(entity, frustum, x, y, z, 1.0F);
        } catch (final RuntimeException | LinkageError e) {
            failed("shouldRender", e);
            return false;
        }
    }

    public static int getOverlayCoords(final LivingEntity entity, final float partialTick) {
        return OverlayTexture.pack(OverlayTexture.u(partialTick),
                OverlayTexture.v(entity != null && (entity.hurtTime > 0 || entity.deathTime > 0)));
    }

    public static float getWhiteOverlayProgress(final EntityRenderer<?, ?> renderer, final LivingEntity entity,
            final float partialTick) {
        return 0.0F;
    }

    public static void renderColoredCutoutModel(final EntityModel<?> model, final Identifier texture, final PoseStack pose,
            final LegacyMultiBufferSource buffers, final int light, final LivingEntity entity, final int color) {
        if (model == null || texture == null || buffers == null) {
            return;
        }
        try {
            final VertexConsumer consumer = buffers.getBuffer(RenderTypes.entityCutout(texture, false));
            model.renderToBuffer(pose, consumer, light, OverlayTexture.NO_OVERLAY, color);
        } catch (final RuntimeException | LinkageError e) {
            failed("renderColoredCutoutModel", e);
        }
    }

    public static net.minecraft.client.renderer.texture.AbstractTexture textureOrRegister(
            final net.minecraft.client.renderer.texture.TextureManager manager, final Identifier id,
            final net.minecraft.client.renderer.texture.AbstractTexture texture) {
        if (texture != null) {
            manager.register(id, texture);
        }
        return manager.getTexture(id);
    }

    public static void bindForSetup(final net.minecraft.client.renderer.texture.TextureManager manager, final Identifier id) {
    }

    public static int textureId(final net.minecraft.client.renderer.texture.AbstractTexture texture) {
        return LegacyTailClient.textureId(texture);
    }

    public static Identifier textureLocation(final net.minecraft.client.renderer.texture.AbstractTexture texture) {
        return null;
    }

    public static void uploadFirstFrame(final TextureAtlasSprite sprite) {
    }

    public static int zeroPadding() {
        return 0;
    }

    public static void renderLineBox(final PoseStack pose, final VertexConsumer consumer, final double x1, final double y1,
            final double z1, final double x2, final double y2, final double z2, final float red, final float green,
            final float blue, final float alpha) {
        try {
            final float[] xs = {(float) x1, (float) x2};
            final float[] ys = {(float) y1, (float) y2};
            final float[] zs = {(float) z1, (float) z2};
            for (int a = 0; a < 2; a++) {
                for (int b = 0; b < 2; b++) {
                    line(pose, consumer, xs[a], ys[b], zs[0], xs[a], ys[b], zs[1], red, green, blue, alpha);
                    line(pose, consumer, xs[a], ys[0], zs[b], xs[a], ys[1], zs[b], red, green, blue, alpha);
                    line(pose, consumer, xs[0], ys[a], zs[b], xs[1], ys[a], zs[b], red, green, blue, alpha);
                }
            }
        } catch (final RuntimeException | LinkageError e) {
            failed("renderLineBox", e);
        }
    }

    public static void renderLineBox(final PoseStack pose, final VertexConsumer consumer, final AABB box,
            final float red, final float green, final float blue, final float alpha) {
        renderLineBox(pose, consumer, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, red, green, blue, alpha);
    }

    private static void line(final PoseStack pose, final VertexConsumer consumer, final float x1, final float y1,
            final float z1, final float x2, final float y2, final float z2, final float red, final float green,
            final float blue, final float alpha) {
        consumer.addVertex(pose.last(), x1, y1, z1).setColor(red, green, blue, alpha);
        consumer.addVertex(pose.last(), x2, y2, z2).setColor(red, green, blue, alpha);
    }

    public static void needsUpdate(final net.minecraft.client.renderer.LevelRenderer renderer) {
    }

    public static void setSectionDirty(final net.minecraft.client.renderer.LevelRenderer renderer, final int x,
            final int y, final int z) {
    }

    public static void captureFrustum(final net.minecraft.client.renderer.LevelRenderer renderer) {
    }

    public static void killFrustum(final net.minecraft.client.renderer.LevelRenderer renderer) {
    }

    public static boolean showEntityOutlines(final net.minecraft.client.renderer.LevelRenderer renderer) {
        return false;
    }

    public static net.minecraft.client.renderer.culling.Frustum cullingFrustum(
            final net.minecraft.client.renderer.LevelRenderer renderer) {
        return Minecraft.getInstance().gameRenderer.mainCamera().getCullFrustum();
    }

    public static void processBlurEffect(final net.minecraft.client.renderer.GameRenderer renderer, final float delta) {
    }

    public static net.minecraft.client.renderer.MapRenderer getMapRenderer(
            final net.minecraft.client.renderer.GameRenderer renderer) {
        return Minecraft.getInstance().getMapRenderer();
    }

    public static Matrix4f getProjectionMatrix(final net.minecraft.client.renderer.GameRenderer renderer, final double fov) {
        return new Matrix4f();
    }

    public static float getRenderDistance(final net.minecraft.client.renderer.GameRenderer renderer) {
        try {
            return Minecraft.getInstance().options.getEffectiveRenderDistance();
        } catch (final RuntimeException | LinkageError e) {
            return 8.0F;
        }
    }

    public static void loadEffect(final net.minecraft.client.renderer.GameRenderer renderer, final Identifier id) {
    }

    public static boolean isPanoramicMode(final net.minecraft.client.renderer.GameRenderer renderer) {
        return false;
    }

    public static void render(final net.minecraft.client.renderer.GameRenderer renderer,
            final net.minecraft.client.DeltaTracker delta, final boolean tick) {
    }

    public static void resetProjectionMatrix(final net.minecraft.client.renderer.GameRenderer renderer, final Matrix4f matrix) {
    }

    public static void displayItemActivation(final net.minecraft.client.renderer.GameRenderer renderer,
            final net.minecraft.world.item.ItemStack stack) {
    }

    public static double getFov(final net.minecraft.client.renderer.GameRenderer renderer,
            final net.minecraft.client.Camera camera, final float partialTick, final boolean useFovSetting) {
        try {
            return camera.getFov();
        } catch (final RuntimeException | LinkageError e) {
            return 70.0D;
        }
    }

    public static void shutdownEffect(final net.minecraft.client.renderer.GameRenderer renderer) {
    }

    public static boolean effectActive(final net.minecraft.client.renderer.GameRenderer renderer) {
        return false;
    }

    public static net.minecraft.client.renderer.PostChain postEffect(
            final net.minecraft.client.renderer.GameRenderer renderer) {
        return null;
    }

    public static float darkenWorldAmount(final net.minecraft.client.renderer.GameRenderer renderer) {
        try {
            return renderer.bossOverlayWorldDarkening(1.0F);
        } catch (final RuntimeException | LinkageError e) {
            return 0.0F;
        }
    }

    private static final class ParticleState {
        private float red = 1.0F;
        private float green = 1.0F;
        private float blue = 1.0F;
        private float alpha = 1.0F;
        private float roll;
        private float oldRoll;
    }

    private static final Map<Object, ParticleState> PARTICLE_STATES = Collections.synchronizedMap(new WeakHashMap<>());

    private static ParticleState particleState(final Object particle) {
        return PARTICLE_STATES.computeIfAbsent(particle, unused -> new ParticleState());
    }

    public static float particleRed(final Object particle) {
        return particleState(particle).red;
    }

    public static void setParticleRed(final Object particle, final float value) {
        particleState(particle).red = value;
    }

    public static float particleGreen(final Object particle) {
        return particleState(particle).green;
    }

    public static void setParticleGreen(final Object particle, final float value) {
        particleState(particle).green = value;
    }

    public static float particleBlue(final Object particle) {
        return particleState(particle).blue;
    }

    public static void setParticleBlue(final Object particle, final float value) {
        particleState(particle).blue = value;
    }

    public static float particleAlpha(final Object particle) {
        return particleState(particle).alpha;
    }

    public static void setParticleAlpha(final Object particle, final float value) {
        particleState(particle).alpha = value;
    }

    public static float particleRoll(final Object particle) {
        return particleState(particle).roll;
    }

    public static void setParticleRoll(final Object particle, final float value) {
        particleState(particle).roll = value;
    }

    public static float particleOldRoll(final Object particle) {
        return particleState(particle).oldRoll;
    }

    public static void setParticleOldRoll(final Object particle, final float value) {
        particleState(particle).oldRoll = value;
    }

    public static TextureAtlas particleAtlas(final net.minecraft.client.particle.ParticleEngine engine) {
        try {
            return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(TextureAtlas.LOCATION_PARTICLES);
        } catch (final RuntimeException | LinkageError e) {
            return null;
        }
    }

    public static void crack(final net.minecraft.client.particle.ParticleEngine engine,
            final net.minecraft.core.BlockPos pos, final Direction direction) {
        try {
            final net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;
            if (level != null && pos != null && direction != null) {
                level.addBreakingBlockEffects(pos, direction, false);
            }
        } catch (final RuntimeException | LinkageError e) {
            failed("crack", e);
        }
    }

    public static void registerParticle(final net.minecraft.client.particle.ParticleEngine engine,
            final net.minecraft.core.particles.ParticleType<?> type,
            final net.minecraft.client.particle.ParticleProvider<?> provider) {
    }

    private static final LegacyDimensionSpecialEffects NEUTRAL_EFFECTS =
            new LegacyDimensionSpecialEffects(192.0F, true, LegacyDimensionSpecialEffects.SkyType.NORMAL, false, false) {
            };

    public static LegacyDimensionSpecialEffects effects(final net.minecraft.client.multiplayer.ClientLevel level) {
        return NEUTRAL_EFFECTS;
    }

    public static Vec3 cloudColor(final net.minecraft.client.multiplayer.ClientLevel level, final Vec3 camera,
            final float partialTick) {
        return WHITE;
    }

    public static Vec3 skyColor(final net.minecraft.client.multiplayer.ClientLevel level, final Vec3 camera,
            final float partialTick) {
        return WHITE;
    }

    public static float skyDarken(final net.minecraft.client.multiplayer.ClientLevel level, final float partialTick) {
        return 1.0F;
    }

    public static net.minecraft.client.renderer.LevelRenderer levelRenderer(
            final net.minecraft.client.multiplayer.ClientLevel level) {
        return Minecraft.getInstance().levelRenderer;
    }

    public static net.minecraft.client.gui.screens.Screen screen(final Minecraft minecraft) {
        return minecraft.gui.screen();
    }

    public static void setScreen(final Minecraft minecraft, final net.minecraft.client.gui.screens.Screen screen) {
        minecraft.gui.setScreen(screen);
    }

    public static boolean sectionPath(final Minecraft minecraft) {
        return false;
    }

    public static void setSectionPath(final Minecraft minecraft, final boolean value) {
    }

    public static boolean sectionVisibility(final Minecraft minecraft) {
        return false;
    }

    public static void setSectionVisibility(final Minecraft minecraft, final boolean value) {
    }

    public static LegacyMapDecorationTextureManager mapDecorationTextures(final Minecraft minecraft) {
        return new LegacyMapDecorationTextureManager(minecraft.getTextureManager());
    }

    public static void fillGradient(final net.minecraft.client.gui.GuiGraphicsExtractor graphics, final RenderType type,
            final int x1, final int y1, final int x2, final int y2, final int colorFrom, final int colorTo, final int z) {
        graphics.fillGradient(x1, y1, x2, y2, colorFrom, colorTo);
    }

    public static void fill(final net.minecraft.client.gui.GuiGraphicsExtractor graphics, final RenderType type,
            final int x1, final int y1, final int x2, final int y2, final int color, final int z) {
        graphics.fill(x1, y1, x2, y2, color);
    }

    public static float shade(final Object level, final Direction direction, final boolean shade) {
        return 1.0F;
    }

    public static float shade(final Object level, final float x, final float y, final float z, final boolean shade) {
        return 1.0F;
    }

    public static net.minecraft.client.renderer.entity.ArmorModelSet<HumanoidModel<?>> armorInner(
            final HumanoidModel<?> model) {
        return new net.minecraft.client.renderer.entity.ArmorModelSet<>(model, model, model, model);
    }

    public static net.minecraft.client.renderer.entity.ArmorModelSet<HumanoidModel<?>> armorOuter(
            final HumanoidModel<?> model) {
        return new net.minecraft.client.renderer.entity.ArmorModelSet<>(model, model, model, model);
    }

    public static HumanoidModel<?> armorInnerBack(final net.minecraft.client.renderer.entity.ArmorModelSet<?> set) {
        return set == null ? null : (HumanoidModel<?>) set.head();
    }

    public static HumanoidModel<?> armorOuterBack(final net.minecraft.client.renderer.entity.ArmorModelSet<?> set) {
        return set == null ? null : (HumanoidModel<?>) set.head();
    }

    public static net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer armorEquipment(
            final net.minecraft.client.resources.model.ModelManager manager) {
        final Minecraft minecraft = Minecraft.getInstance();
        final net.minecraft.client.renderer.entity.EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        if (EQUIPMENT_ASSETS == null || dispatcher == null) {
            return null;
        }
        try {
            return new net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer(
                    (net.minecraft.client.resources.model.EquipmentAssetManager) EQUIPMENT_ASSETS.invoke(dispatcher),
                    minecraft.getPalettedTextureManager());
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static final java.lang.invoke.MethodHandle EQUIPMENT_ASSETS = equipmentAssetsGetter();

    private static java.lang.invoke.MethodHandle equipmentAssetsGetter() {
        try {
            return java.lang.invoke.MethodHandles.privateLookupIn(
                    net.minecraft.client.renderer.entity.EntityRenderDispatcher.class, java.lang.invoke.MethodHandles.lookup())
                    .findGetter(net.minecraft.client.renderer.entity.EntityRenderDispatcher.class, "equipmentAssets",
                            net.minecraft.client.resources.model.EquipmentAssetManager.class);
        } catch (final ReflectiveOperationException e) {
            return null;
        }
    }

    public static net.minecraft.client.resources.model.ModelManager armorEquipmentBack(
            final net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer renderer) {
        return null;
    }

    public static boolean clearPose(final PoseStack pose) {
        final boolean changed = !pose.isEmpty();
        pose.setIdentity();
        return changed;
    }

    public static void prepareImage(final int texture, final int mipLevel, final int width, final int height) {
    }

    public static int generateTextureId() {
        return 0;
    }

    public static void releaseTextureId(final int texture) {
    }

    public static void applyTransform(final net.minecraft.client.resources.model.cuboid.ItemTransform transform,
            final boolean leftHand, final PoseStack pose) {
        try {
            transform.apply(leftHand, pose.last());
        } catch (final RuntimeException | LinkageError e) {
            failed("applyTransform", e);
        }
    }

    public static Vector3f rotation(final net.minecraft.client.resources.model.cuboid.ItemTransform transform) {
        return new Vector3f(transform.rotation());
    }

    public static Vector3f scale(final net.minecraft.client.resources.model.cuboid.ItemTransform transform) {
        return new Vector3f(transform.scale());
    }

    public static Vector3f translation(final net.minecraft.client.resources.model.cuboid.ItemTransform transform) {
        return new Vector3f(transform.translation());
    }

    public static net.minecraft.client.model.geom.builders.LayerDefinition createBodyModel() {
        return net.minecraft.client.model.object.boat.BoatModel.createBoatModel();
    }

    public static void boatSetupAnim(final net.minecraft.client.model.object.boat.BoatModel model,
            final net.minecraft.world.entity.vehicle.boat.Boat boat, final float limbSwing, final float limbSwingAmount,
            final float ageInTicks, final float netHeadYaw, final float headPitch) {
        try {
            final EntityRenderState state = extract(boat, 1.0F);
            if (state != null) {
                ((Model) model).setupAnim(state);
            }
        } catch (final RuntimeException | LinkageError e) {
            failed("boatSetupAnim", e);
        }
    }

    public static ModelPart waterPatch(final net.minecraft.client.model.object.boat.BoatModel model) {
        return emptyPart();
    }

    public static Map<net.minecraft.world.level.block.SkullBlock.Type,
            net.minecraft.client.model.object.skull.SkullModelBase> createSkullRenderers(
            final net.minecraft.client.model.geom.EntityModelSet models) {
        final Map<net.minecraft.world.level.block.SkullBlock.Type,
                net.minecraft.client.model.object.skull.SkullModelBase> map = new java.util.LinkedHashMap<>();
        try {
            for (final net.minecraft.world.level.block.SkullBlock.Types type :
                    net.minecraft.world.level.block.SkullBlock.Types.values()) {
                map.put(type, net.minecraft.client.renderer.blockentity.SkullBlockRenderer.createModel(models, type));
            }
        } catch (final RuntimeException | LinkageError e) {
            failed("createSkullRenderers", e);
        }
        return map;
    }

    public static net.minecraft.client.Camera berdCamera(
            final net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher dispatcher) {
        return Minecraft.getInstance().gameRenderer.mainCamera();
    }

    public static net.minecraft.world.level.Level berdLevel(
            final net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher dispatcher) {
        return Minecraft.getInstance().level;
    }

    public static LegacyDeferredTooltipRendering deferredTooltip(final Object handler) {
        return null;
    }

    public static net.minecraft.world.inventory.Slot clickedSlot(final Object handler) {
        return null;
    }

    public static void setClickedSlot(final Object handler, final net.minecraft.world.inventory.Slot slot) {
    }

    private static final Map<Object, float[]> ELYTRA = Collections.synchronizedMap(new WeakHashMap<>());

    public static boolean swinging(final net.minecraft.client.player.AbstractClientPlayer player) {
        return player.isSwinging();
    }

    public static float elytraRotX(final Object player) {
        return elytra(player)[0];
    }

    public static void setElytraRotX(final Object player, final float value) {
        elytra(player)[0] = value;
    }

    public static float elytraRotY(final Object player) {
        return elytra(player)[1];
    }

    public static void setElytraRotY(final Object player, final float value) {
        elytra(player)[1] = value;
    }

    public static float elytraRotZ(final Object player) {
        return elytra(player)[2];
    }

    public static void setElytraRotZ(final Object player, final float value) {
        elytra(player)[2] = value;
    }

    private static float[] elytra(final Object player) {
        return ELYTRA.computeIfAbsent(player, unused -> new float[3]);
    }

    public static void handleCameraTransforms(final PoseStack pose, final LegacyBakedModel model,
            final net.minecraft.world.item.ItemDisplayContext context, final boolean leftHand) {
    }

    public static Identifier armorTexture(final Entity entity, final net.minecraft.world.item.ItemStack stack,
            final LegacyArmorMaterial.Layer layer, final boolean innerModel,
            final net.minecraft.world.entity.EquipmentSlot slot) {
        if (layer == null) {
            return net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation();
        }
        final Identifier texture = layer.texture(innerModel);
        return texture == null ? net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation() : texture;
    }

    private static com.mojang.renderpearl.api.vertex.VertexFormatElement element(final String name) {
        return new com.mojang.renderpearl.api.vertex.VertexFormatElement(name, 0,
                com.mojang.renderpearl.api.GpuFormat.RGB32_FLOAT);
    }

    public static com.mojang.renderpearl.api.vertex.VertexFormatElement elementPosition() {
        return element("position");
    }

    public static com.mojang.renderpearl.api.vertex.VertexFormatElement elementColor() {
        return element("color");
    }

    public static com.mojang.renderpearl.api.vertex.VertexFormatElement elementUv0() {
        return element("uv0");
    }

    public static com.mojang.renderpearl.api.vertex.VertexFormatElement elementUv() {
        return element("uv");
    }

    public static com.mojang.renderpearl.api.vertex.VertexFormatElement elementUv1() {
        return element("uv1");
    }

    public static com.mojang.renderpearl.api.vertex.VertexFormatElement elementUv2() {
        return element("uv2");
    }

    public static com.mojang.renderpearl.api.vertex.VertexFormatElement elementNormal() {
        return element("normal");
    }

    public static int elementIndex(final com.mojang.renderpearl.api.vertex.VertexFormatElement element) {
        return 0;
    }

    public static int elementCount(final com.mojang.renderpearl.api.vertex.VertexFormatElement element) {
        return 4;
    }

    public static int elementByteSize(final com.mojang.renderpearl.api.vertex.VertexFormatElement element) {
        return 16;
    }

    public static int elementMask(final com.mojang.renderpearl.api.vertex.VertexFormatElement element) {
        return 0;
    }

    public static LegacyVertexFormatType elementType(final com.mojang.renderpearl.api.vertex.VertexFormatElement element) {
        return LegacyVertexFormatType.FLOAT;
    }

    public static LegacyVertexFormatUsage elementUsage(final com.mojang.renderpearl.api.vertex.VertexFormatElement element) {
        return LegacyVertexFormatUsage.GENERIC;
    }

    public static com.mojang.renderpearl.api.vertex.VertexFormatElement elementById(final int id) {
        return null;
    }

    public static Stream<com.mojang.renderpearl.api.vertex.VertexFormatElement> elementsFromMask(final int mask) {
        return Stream.empty();
    }

    public static com.mojang.renderpearl.api.vertex.VertexFormatElement registerElement(final int id, final int index,
            final LegacyVertexFormatType type, final LegacyVertexFormatUsage usage, final int count) {
        return null;
    }

    public static void setupElement(final com.mojang.renderpearl.api.vertex.VertexFormatElement element, final int index,
            final long offset, final int stride) {
    }

    public static LegacySpriteTicker createTicker(final TextureAtlasSprite sprite) {
        return null;
    }

    public static void setDeferredTooltip(final Object handler, final LegacyDeferredTooltipRendering rendering) {
    }

    public static LegacyShaderInstance postEffectOf(final net.minecraft.client.renderer.PostPass pass) {
        synchronized (POST_EFFECTS) {
            return POST_EFFECTS.computeIfAbsent(pass, key -> new LegacyShaderInstance(null, "post", null));
        }
    }

    private static final java.util.Map<net.minecraft.client.renderer.PostPass, LegacyShaderInstance> POST_EFFECTS =
            new java.util.WeakHashMap<>();

    public static String postPassName(final net.minecraft.client.renderer.PostPass pass) {
        return "";
    }

    public static void prepareImageKeep(final int texture, final int mipLevel, final int size) {
    }

    private static void failed(final String hook, final Throwable error) {
        LOGGER.debug("legacy {} hook failed: {}", hook, error.toString());
    }
}
