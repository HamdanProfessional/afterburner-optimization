package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Optional;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.OctahedralGroup;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public final class LegacyTailClient {
    private LegacyTailClient() {
    }

    public static BlockModelRotation rotation(final int x, final int y) {
        final int rx = Math.floorMod(x, 360);
        final int ry = Math.floorMod(y, 360);
        OctahedralGroup group = OctahedralGroup.IDENTITY;
        for (int i = 0; i < ry; i += 90) {
            group = group.compose(OctahedralGroup.ROT_90_Y_NEG);
        }
        for (int i = 0; i < rx; i += 90) {
            group = group.compose(OctahedralGroup.ROT_90_X_NEG);
        }
        return BlockModelRotation.get(group);
    }

    public static BlockModelRotation x0Y0() {
        return rotation(0, 0);
    }

    public static BlockModelRotation x0Y90() {
        return rotation(0, 90);
    }

    public static BlockModelRotation x0Y180() {
        return rotation(0, 180);
    }

    public static BlockModelRotation x0Y270() {
        return rotation(0, 270);
    }

    public static BlockModelRotation x90Y0() {
        return rotation(90, 0);
    }

    public static BlockModelRotation x90Y90() {
        return rotation(90, 90);
    }

    public static BlockModelRotation x90Y180() {
        return rotation(90, 180);
    }

    public static BlockModelRotation x90Y270() {
        return rotation(90, 270);
    }

    public static BlockModelRotation x180Y0() {
        return rotation(180, 0);
    }

    public static BlockModelRotation x180Y90() {
        return rotation(180, 90);
    }

    public static BlockModelRotation x180Y180() {
        return rotation(180, 180);
    }

    public static BlockModelRotation x180Y270() {
        return rotation(180, 270);
    }

    public static BlockModelRotation x270Y0() {
        return rotation(270, 0);
    }

    public static BlockModelRotation x270Y90() {
        return rotation(270, 90);
    }

    public static BlockModelRotation x270Y180() {
        return rotation(270, 180);
    }

    public static BlockModelRotation x270Y270() {
        return rotation(270, 270);
    }

    public static int textureId(final AbstractTexture texture) {
        try {
            return texture.getTexture() instanceof final com.mojang.renderpearl.backend.opengl.GlTexture gl
                    ? gl.glId() : -1;
        } catch (final RuntimeException | LinkageError e) {
            return -1;
        }
    }

    public static void bindTexture(final AbstractTexture texture) {
    }

    public static void releaseTextureId(final AbstractTexture texture) {
    }

    public static void setTextureFilter(final AbstractTexture texture, final boolean blur, final boolean mipmap) {
    }

    public static int vertexOffset(final VertexFormat format, final VertexFormatElement element) {
        for (final VertexFormatElement candidate : format.getElements()) {
            if (candidate.name().equalsIgnoreCase(element.name())) {
                return candidate.offset();
            }
        }
        return -1;
    }

    public static float tintGetterShade(final BlockAndTintGetter level, final Direction direction,
            final boolean shade) {
        return shade ? level.cardinalLighting().byFace(direction) : 1.0F;
    }

    public static int overlayCoords(final LivingEntity entity, final float whiteOverlay) {
        return OverlayTexture.pack(OverlayTexture.u(whiteOverlay),
                OverlayTexture.v(entity.hurtTime > 0 || entity.deathTime > 0));
    }

    public static void setAllVisible(final HumanoidModel<?> model, final boolean visible) {
        final ModelPart root = model.root();
        for (final ModelPart part : root.getAllParts()) {
            if (part != root) {
                part.visible = visible;
            }
        }
    }

    private static final MethodType SETUP_ANIM = MethodType.methodType(void.class, LivingEntity.class, float.class,
            float.class, float.class, float.class, float.class);
    private static final ClassValue<Optional<MethodHandle>> SETUP_OVERRIDES = legacyOverrides("setupAnim", SETUP_ANIM);

    private static ClassValue<Optional<MethodHandle>> legacyOverrides(final String name, final MethodType type) {
        return new ClassValue<>() {
            @Override
            protected Optional<MethodHandle> computeValue(final Class<?> start) {
                for (Class<?> owner = start; owner != null && owner != Object.class && !gameClass(owner);
                        owner = owner.getSuperclass()) {
                    try {
                        owner.getDeclaredMethod(name, type.parameterArray());
                        return Optional.of(MethodHandles.privateLookupIn(owner, MethodHandles.lookup())
                                .findVirtual(owner, name, type));
                    } catch (final NoSuchMethodException e) {
                    } catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
                        return Optional.empty();
                    }
                }
                return Optional.empty();
            }
        };
    }

    private static boolean gameClass(final Class<?> type) {
        final String name = type.getName();
        return name.startsWith("net.minecraft.") || name.startsWith("net.neoforged.") || name.startsWith("net.minecraftforge.")
                || name.startsWith("com.mojang.");
    }

    private static Object invokeOwn(final MethodHandle own, final Object self, final Object a, final Object b,
            final Object c, final Object d) {
        try {
            return own.invoke(self, a, b, c, d);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }
    public static void setupAnim(final HumanoidModel<?> model, final LivingEntity entity, final float limbSwing,
            final float limbSwingAmount, final float ageInTicks, final float netHeadYaw, final float headPitch) {
        final MethodHandle override = SETUP_OVERRIDES.get(model.getClass()).orElse(null);
        if (override == null) {
            setupAnimBase(model, entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            return;
        }
        try {
            override.invoke(model, entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void setupAnimBase(final HumanoidModel<?> model, final LivingEntity entity, final float limbSwing,
            final float limbSwingAmount, final float ageInTicks, final float netHeadYaw, final float headPitch) {
        final HumanoidRenderState state = humanoidState(model, entity);
        state.walkAnimationPos = limbSwing;
        state.walkAnimationSpeed = limbSwingAmount;
        state.ageInTicks = ageInTicks;
        state.yRot = netHeadYaw;
        state.xRot = headPitch;
        ((HumanoidModel) model).setupAnim(state);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static HumanoidRenderState humanoidState(final HumanoidModel<?> model, final LivingEntity entity) {
        HumanoidRenderState state = null;
        if (entity != null) {
            try {
                final EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
                if (renderer != null && renderer.createRenderState(entity, 1.0F) instanceof final HumanoidRenderState humanoid) {
                    state = humanoid;
                }
            } catch (final RuntimeException e) {
            }
        }
        if (model instanceof PlayerModel && !(state instanceof AvatarRenderState)) {
            return new AvatarRenderState();
        }
        return state != null ? state : new HumanoidRenderState();
    }

    private static final MethodType ENTITY_SETUP_ANIM = MethodType.methodType(void.class, Entity.class, float.class,
            float.class, float.class, float.class, float.class);
    private static final ClassValue<Optional<MethodHandle>> ENTITY_SETUP_OVERRIDES =
            legacyOverrides("setupAnim", ENTITY_SETUP_ANIM);

    public static void entitySetupAnim(final EntityModel<?> model, final Entity entity, final float limbSwing,
            final float limbSwingAmount, final float ageInTicks, final float netHeadYaw, final float headPitch) {
        if (model instanceof final HumanoidModel<?> humanoid && (entity == null || entity instanceof LivingEntity)) {
            setupAnim(humanoid, (LivingEntity) entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            return;
        }
        final MethodHandle override = ENTITY_SETUP_OVERRIDES.get(model.getClass()).orElse(null);
        if (override == null) {
            return;
        }
        try {
            override.invoke(model, entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private static final MethodType OLD_ARMOR_MODEL = MethodType.methodType(HumanoidModel.class, LivingEntity.class,
            ItemStack.class, EquipmentSlot.class, HumanoidModel.class);
    private static final MethodType OLD_GENERIC_ARMOR_MODEL = OLD_ARMOR_MODEL.changeReturnType(Model.class);
    private static final ClassValue<Optional<MethodHandle>> ARMOR_OVERRIDES =
            legacyOverrides("getHumanoidArmorModel", OLD_ARMOR_MODEL);
    private static final ClassValue<Optional<MethodHandle>> GENERIC_ARMOR_OVERRIDES =
            legacyOverrides("getGenericArmorModel", OLD_GENERIC_ARMOR_MODEL);

    public static HumanoidModel<?> armorModel(final IClientItemExtensions extensions, final LivingEntity entity,
            final ItemStack stack, final EquipmentSlot slot, final HumanoidModel<?> original) {
        final MethodHandle own = ARMOR_OVERRIDES.get(extensions.getClass()).orElse(null);
        if (own != null) {
            return (HumanoidModel<?>) invokeOwn(own, extensions, entity, stack, slot, original);
        }
        return extensions.getHumanoidArmorModel(
                entityState(entity) instanceof final LivingEntityRenderState living ? living : new LivingEntityRenderState(),
                stack, slot, original);
    }

    public static Model<?> genericArmorModel(final IClientItemExtensions extensions, final LivingEntity entity,
            final ItemStack stack, final EquipmentSlot slot, final HumanoidModel<?> original) {
        final MethodHandle own = GENERIC_ARMOR_OVERRIDES.get(extensions.getClass()).orElse(null);
        if (own != null) {
            return (Model<?>) invokeOwn(own, extensions, entity, stack, slot, original);
        }
        if (ARMOR_OVERRIDES.get(extensions.getClass()).isPresent()) {
            return armorModel(extensions, entity, stack, slot, original);
        }
        return extensions.getGenericArmorModel(
                entityState(entity) instanceof final HumanoidRenderState humanoid ? humanoid : new HumanoidRenderState(),
                stack, slot, original);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static EntityRenderState entityState(final LivingEntity entity) {
        if (entity == null) {
            return null;
        }
        try {
            final EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
            return renderer == null ? null : renderer.createRenderState(entity, 1.0F);
        } catch (final RuntimeException e) {
            return null;
        }
    }

    public static void renderRightHand(final AvatarRenderer<?> renderer, final PoseStack pose,
            final LegacyMultiBufferSource buffers, final int light, final AbstractClientPlayer player) {
        renderHand(renderer, pose, buffers, light, player, true);
    }

    public static void renderLeftHand(final AvatarRenderer<?> renderer, final PoseStack pose,
            final LegacyMultiBufferSource buffers, final int light, final AbstractClientPlayer player) {
        renderHand(renderer, pose, buffers, light, player, false);
    }

    private static void renderHand(final AvatarRenderer<?> renderer, final PoseStack pose,
            final LegacyMultiBufferSource buffers, final int light, final AbstractClientPlayer player, final boolean right) {
        if (!(buffers instanceof final LegacyRecordingBufferSource recording) || recording.target() == null
                || player == null || renderer == null) {
            return;
        }
        final Identifier skin = player.getSkin().body().texturePath();
        if (right) {
            renderer.renderRightHand(pose, recording.target(), light, skin,
                    player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        } else {
            renderer.renderLeftHand(pose, recording.target(), light, skin,
                    player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
        }
    }

    public static ModelLayerLocation playerOuterArmor() {
        return ModelLayers.PLAYER_ARMOR.chest();
    }

    public static ModelLayerLocation playerInnerArmor() {
        return ModelLayers.PLAYER_ARMOR.legs();
    }

    public static ModelLayerLocation playerSlimOuterArmor() {
        return ModelLayers.PLAYER_SLIM_ARMOR.chest();
    }

    public static ModelLayerLocation playerSlimInnerArmor() {
        return ModelLayers.PLAYER_SLIM_ARMOR.legs();
    }

    public static ModelLayerLocation zombieOuterArmor() {
        return ModelLayers.ZOMBIE_ARMOR.chest();
    }

    public static ModelLayerLocation zombieInnerArmor() {
        return ModelLayers.ZOMBIE_ARMOR.legs();
    }

    public static ModelLayerLocation strayOuterArmor() {
        return ModelLayers.STRAY_ARMOR.chest();
    }

    public static ModelLayerLocation strayInnerArmor() {
        return ModelLayers.STRAY_ARMOR.legs();
    }

    public static ModelLayerLocation skeletonOuterArmor() {
        return ModelLayers.SKELETON_ARMOR.chest();
    }

    public static ModelLayerLocation skeletonInnerArmor() {
        return ModelLayers.SKELETON_ARMOR.legs();
    }

    public static ModelLayerLocation witherSkeletonOuterArmor() {
        return ModelLayers.WITHER_SKELETON_ARMOR.chest();
    }

    public static ModelLayerLocation witherSkeletonInnerArmor() {
        return ModelLayers.WITHER_SKELETON_ARMOR.legs();
    }

    public static ModelLayerLocation huskOuterArmor() {
        return ModelLayers.HUSK_ARMOR.chest();
    }

    public static ModelLayerLocation huskInnerArmor() {
        return ModelLayers.HUSK_ARMOR.legs();
    }

    public static ModelLayerLocation drownedOuterArmor() {
        return ModelLayers.DROWNED_ARMOR.chest();
    }

    public static ModelLayerLocation drownedInnerArmor() {
        return ModelLayers.DROWNED_ARMOR.legs();
    }

    public static ModelLayerLocation giantOuterArmor() {
        return ModelLayers.GIANT_ARMOR.chest();
    }

    public static ModelLayerLocation giantInnerArmor() {
        return ModelLayers.GIANT_ARMOR.legs();
    }

    public static ModelLayerLocation piglinOuterArmor() {
        return ModelLayers.PIGLIN_ARMOR.chest();
    }

    public static ModelLayerLocation piglinInnerArmor() {
        return ModelLayers.PIGLIN_ARMOR.legs();
    }

    public static ModelLayerLocation piglinBruteOuterArmor() {
        return ModelLayers.PIGLIN_BRUTE_ARMOR.chest();
    }

    public static ModelLayerLocation piglinBruteInnerArmor() {
        return ModelLayers.PIGLIN_BRUTE_ARMOR.legs();
    }

    public static ModelLayerLocation zombifiedPiglinOuterArmor() {
        return ModelLayers.ZOMBIFIED_PIGLIN_ARMOR.chest();
    }

    public static ModelLayerLocation zombifiedPiglinInnerArmor() {
        return ModelLayers.ZOMBIFIED_PIGLIN_ARMOR.legs();
    }

    public static ModelLayerLocation zombieVillagerOuterArmor() {
        return ModelLayers.ZOMBIE_VILLAGER_ARMOR.chest();
    }

    public static ModelLayerLocation zombieVillagerInnerArmor() {
        return ModelLayers.ZOMBIE_VILLAGER_ARMOR.legs();
    }

    public static ModelLayerLocation armorStandOuterArmor() {
        return ModelLayers.ARMOR_STAND_ARMOR.chest();
    }

    public static ModelLayerLocation armorStandInnerArmor() {
        return ModelLayers.ARMOR_STAND_ARMOR.legs();
    }

    public static ModelLayerLocation boggedOuterArmor() {
        return ModelLayers.BOGGED_ARMOR.chest();
    }

    public static ModelLayerLocation boggedInnerArmor() {
        return ModelLayers.BOGGED_ARMOR.legs();
    }

    public static Style styleAtWidth(final StringSplitter splitter, final FormattedCharSequence text, final int width) {
        final float[] left = {width};
        final Style[] found = {null};
        text.accept((index, style, codePoint) -> {
            left[0] -= splitter.stringWidth(FormattedText.of(Character.toString(codePoint), style));
            if (left[0] < 0) {
                found[0] = style;
                return false;
            }
            return true;
        });
        return found[0];
    }

    public static Style styleAtWidth(final StringSplitter splitter, final FormattedText text, final int width) {
        final float[] left = {width};
        return text.visit((style, string) -> {
            for (int i = 0; i < string.length();) {
                final int codePoint = string.codePointAt(i);
                left[0] -= splitter.stringWidth(FormattedText.of(Character.toString(codePoint), style));
                if (left[0] < 0) {
                    return Optional.of(style);
                }
                i += Character.charCount(codePoint);
            }
            return Optional.<Style>empty();
        }, Style.EMPTY).orElse(null);
    }
}
