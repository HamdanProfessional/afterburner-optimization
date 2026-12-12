package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Constructor;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LegacyRendererHooks {
    private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner/Legacy");
    private static final Set<Class<?>> FAILED = ConcurrentHashMap.newKeySet();

    private static final ClassValue<Constructor<? extends EntityRenderState>> STATE_CONSTRUCTORS = new ClassValue<>() {
        @Override
        protected Constructor<? extends EntityRenderState> computeValue(final Class<?> renderer) {
            final Class<? extends EntityRenderState> type;
            try {
                type = stateClass(renderer);
            } catch (final RuntimeException | LinkageError e) {
                LOGGER.warn("1.21 renderer {} has a render state 26.3 can't read ({}); it gets a plain EntityRenderState",
                        renderer.getName(), e.toString());
                return entityRenderStateConstructor();
            }
            try {
                return type.getConstructor();
            } catch (final NoSuchMethodException | RuntimeException e) {
                LOGGER.warn("1.21 renderer {} needs a render state 26.3 can't make ({}); it gets a plain EntityRenderState",
                        renderer.getName(), e.toString());
                return entityRenderStateConstructor();
            }
        }
    };

    private LegacyRendererHooks() {
    }

    public static EntityRenderState entityCreateRenderState(final EntityRenderer<?, ?> self) {
        try {
            return STATE_CONSTRUCTORS.get(self.getClass()).newInstance();
        } catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOGGER.warn("1.21 renderer {} could not make its render state ({}); it gets a plain EntityRenderState",
                    self.getClass().getName(), e.toString());
            return new EntityRenderState();
        }
    }

    public static void entitySubmit(final EntityRenderer<?, ?> self, final EntityRenderState state, final PoseStack pose,
            final SubmitNodeCollector collector, final CameraRenderState camera, final MethodHandle old) {
        final LegacyRenderStateAccess access = access(state);
        if (access == null || !(access.afterburner$source() instanceof final Entity entity)) {
            return;
        }
        final float partialTick = access.afterburner$partialTick();
        final float yaw = state instanceof final LivingEntityRenderState living ? living.bodyRot : entity.getViewYRot(partialTick);
        final LegacyRecordingBufferSource source = new LegacyRecordingBufferSource(collector);
        try {
            old.invoke(self, entity, yaw, partialTick, isolated(pose), source, state.lightCoords);
        } catch (final Throwable error) {
            failed(self, error);
            return;
        }
        source.submitTo(collector);
    }

    public static Identifier livingEntityTextureLocation(final LivingEntityRenderer<?, ?, ?> self,
            final LivingEntityRenderState state, final MethodHandle old) {
        return textureLocation(self, state, old);
    }

    public static Identifier arrowTextureLocation(final ArrowRenderer<?, ?> self, final ArrowRenderState state,
            final MethodHandle old) {
        return textureLocation(self, state, old);
    }

    public static BlockEntityRenderState blockEntityCreateRenderState(final BlockEntityRenderer<?, ?> self) {
        return new BlockEntityRenderState();
    }

    public static void blockEntitySubmit(final BlockEntityRenderer<?, ?> self, final BlockEntityRenderState state,
            final PoseStack pose, final SubmitNodeCollector collector, final CameraRenderState camera,
            final MethodHandle old) {
        final BlockEntity blockEntity = blockEntity(state);
        if (blockEntity == null) {
            return;
        }
        final LegacyRenderStateAccess access = access(state);
        final float partialTick = access == null ? 0.0F : access.afterburner$partialTick();
        final LegacyRecordingBufferSource source = new LegacyRecordingBufferSource(collector);
        try {
            old.invoke(self, blockEntity, partialTick, isolated(pose), source, state.lightCoords, OverlayTexture.NO_OVERLAY);
        } catch (final Throwable error) {
            failed(self, error);
            return;
        }
        source.submitTo(collector);
    }

    public static void blockEntityNoSubmit(final BlockEntityRenderer<?, ?> self, final BlockEntityRenderState state,
            final PoseStack pose, final SubmitNodeCollector collector, final CameraRenderState camera) {
    }

    public static void layerSubmit(final RenderLayer<?, ?> self, final PoseStack pose, final SubmitNodeCollector collector,
            final int packedLight, final EntityRenderState state, final float netHeadYaw, final float headPitch,
            final MethodHandle old) {
        final LegacyRenderStateAccess access = access(state);
        if (access == null || !(access.afterburner$source() instanceof final Entity entity)) {
            return;
        }
        final float partialTick = access.afterburner$partialTick();
        final float limbSwing;
        final float limbSwingAmount;
        if (state instanceof final LivingEntityRenderState living) {
            limbSwing = living.walkAnimationPos;
            limbSwingAmount = living.walkAnimationSpeed;
        } else {
            limbSwing = 0.0F;
            limbSwingAmount = 0.0F;
        }
        final LegacyRecordingBufferSource source = new LegacyRecordingBufferSource(collector);
        try {
            old.invoke(self, isolated(pose), source, packedLight, entity, limbSwing, limbSwingAmount, partialTick, state.ageInTicks,
                    netHeadYaw, headPitch);
        } catch (final Throwable error) {
            failed(self, error);
            return;
        }
        source.submitTo(collector);
    }

    public static void layerNoSubmit(final RenderLayer<?, ?> self, final PoseStack pose, final SubmitNodeCollector collector,
            final int packedLight, final EntityRenderState state, final float netHeadYaw, final float headPitch) {
    }

    private static PoseStack isolated(final PoseStack pose) {
        final PoseStack own = new PoseStack();
        own.last().set(pose.last());
        return own;
    }

    private static LegacyRenderStateAccess access(final Object state) {
        return state instanceof final LegacyRenderStateAccess access ? access : null;
    }

    private static Entity entity(final EntityRenderState state) {
        final LegacyRenderStateAccess access = access(state);
        return access != null && access.afterburner$source() instanceof final Entity entity ? entity : null;
    }

    private static BlockEntity blockEntity(final BlockEntityRenderState state) {
        final LegacyRenderStateAccess access = access(state);
        if (access != null && access.afterburner$source() instanceof final BlockEntity blockEntity) {
            return blockEntity;
        }
        final BlockPos pos = state.blockPos;
        if (pos == null) {
            return null;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft == null ? null : minecraft.level;
        if (level == null) {
            return null;
        }
        final BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity != null && blockEntity.getType() == state.blockEntityType ? blockEntity : null;
    }

    private static Identifier textureLocation(final Object self, final EntityRenderState state, final MethodHandle old) {
        final Entity entity = entity(state);
        if (entity != null) {
            try {
                final Object location = old.invoke(self, entity);
                if (location instanceof final Identifier identifier) {
                    return identifier;
                }
            } catch (final Throwable error) {
                failed(self, error);
            }
        }
        return MissingTextureAtlasSprite.getLocation();
    }

    private static void failed(final Object renderer, final Throwable error) {
        if (FAILED.add(renderer.getClass())) {
            LOGGER.warn("1.21 renderer {} fails on 26.3 ({}); its old render is skipped (a warning once per class)",
                    renderer.getClass().getName(), error.toString());
        }
    }

    private static Class<? extends EntityRenderState> stateClass(final Class<?> renderer) {
        Class<?> minecraft = renderer;
        while (minecraft != null && !minecraft.getName().startsWith("net.minecraft.")) {
            minecraft = minecraft.getSuperclass();
        }
        if (minecraft == null) {
            return EntityRenderState.class;
        }
        final Class<?> bound = mostSpecific(stateBounds(minecraft.getTypeParameters()));
        if (bound != null) {
            return bound.asSubclass(EntityRenderState.class);
        }
        Class<?> current = minecraft;
        while (current != null) {
            final Type supertype = current.getGenericSuperclass();
            if (!(supertype instanceof final ParameterizedType parameterized)) {
                current = current.getSuperclass();
                continue;
            }
            final Class<?> actual = mostSpecific(stateBounds(parameterized.getActualTypeArguments()));
            if (actual != null) {
                return actual.asSubclass(EntityRenderState.class);
            }
            current = rawClass(parameterized.getRawType());
        }
        return EntityRenderState.class;
    }

    private static Class<?>[] stateBounds(final Type[] types) {
        final Class<?>[] found = new Class<?>[types.length];
        for (int i = 0; i < types.length; i++) {
            final Class<?> raw = rawClass(types[i]);
            if (raw != null && EntityRenderState.class.isAssignableFrom(raw)) {
                found[i] = raw;
            }
        }
        return found;
    }

    private static Class<?>[] stateBounds(final TypeVariable<?>[] parameters) {
        final Class<?>[] found = new Class<?>[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            for (final Type bound : parameters[i].getBounds()) {
                final Class<?> raw = rawClass(bound);
                if (raw != null && EntityRenderState.class.isAssignableFrom(raw)) {
                    found[i] = raw;
                    break;
                }
            }
        }
        return found;
    }

    private static Class<?> mostSpecific(final Class<?>[] candidates) {
        Class<?> best = null;
        for (final Class<?> candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            if (best == null || (best.isAssignableFrom(candidate) && !best.equals(candidate))) {
                best = candidate;
            }
        }
        return best;
    }

    private static Class<?> rawClass(final Type type) {
        if (type instanceof final Class<?> cls) {
            return cls;
        }
        if (type instanceof final ParameterizedType parameterized) {
            final Class<?> raw = rawClass(parameterized.getRawType());
            return raw != null && EntityRenderState.class.isAssignableFrom(raw) ? raw : null;
        }
        return null;
    }

    private static Constructor<? extends EntityRenderState> entityRenderStateConstructor() {
        try {
            return EntityRenderState.class.getConstructor();
        } catch (final NoSuchMethodException e) {
            throw new IllegalStateException("EntityRenderState has no public no-argument constructor", e);
        }
    }
}
