package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

public final class LegacyRenderTail {
    private LegacyRenderTail() {
    }

    private static final class Special {
        static final MethodHandle LIVING = special(LivingEntityRenderer.class, LivingEntity.class);
        static final MethodHandle MOB = special(MobRenderer.class, Mob.class);

        private static MethodHandle special(final Class<?> owner, final Class<?> entity) {
            try {
                return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findSpecial(owner, "shouldShowName",
                        MethodType.methodType(boolean.class, entity, double.class), owner);
            } catch (final ReflectiveOperationException e) {
                throw new IllegalStateException("Can't reach " + owner.getSimpleName() + ".shouldShowName", e);
            }
        }
    }

    private static double distanceSq(final Entity entity) {
        return Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(entity);
    }

    private static boolean call(final MethodHandle check, final Object self, final Entity entity) {
        try {
            return (boolean) check.invoke(self, entity, distanceSq(entity));
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("rawtypes")
    public static boolean superLivingShowName(final LivingEntityRenderer self, final LivingEntity entity) {
        return call(Special.LIVING, self, entity);
    }

    @SuppressWarnings("rawtypes")
    public static boolean superMobShowName(final MobRenderer self, final Mob entity) {
        return call(Special.MOB, self, entity);
    }

    private static boolean bridge(final EntityRenderer<?, ?> self, final Entity entity, final MethodHandle old) {
        try {
            return (boolean) old.invoke((Object) self, (Object) entity);
        } catch (final LinkageError e) {
            return LegacyTailHooks3.superShouldShowName(self, entity);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("rawtypes")
    public static boolean bridgeShowName(final EntityRenderer self, final Entity entity, final double distance,
            final MethodHandle old) {
        return bridge(self, entity, old);
    }

    @SuppressWarnings("rawtypes")
    public static boolean bridgeLivingShowName(final LivingEntityRenderer self, final LivingEntity entity, final double distance,
            final MethodHandle old) {
        return bridge(self, entity, old);
    }

    @SuppressWarnings("rawtypes")
    public static boolean bridgeMobShowName(final MobRenderer self, final Mob entity, final double distance,
            final MethodHandle old) {
        return bridge(self, entity, old);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void translateToHand(final ArmedModel model, final HumanoidArm arm, final PoseStack poseStack) {
        model.translateToHand(null, arm, poseStack);
    }

    public static void narratorSay(final com.mojang.text2speech.Narrator narrator, final String message, final boolean interrupt) {
        narrator.say(message, interrupt, 1.0F);
    }

    private static final class EffectFog implements LegacyMobEffectFogFunction {
        static final EffectFog BLINDNESS = new EffectFog(net.minecraft.world.effect.MobEffects.BLINDNESS);
        static final EffectFog DARKNESS = new EffectFog(net.minecraft.world.effect.MobEffects.DARKNESS);

        private final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect;

        EffectFog(final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
            this.effect = effect;
        }

        @Override
        public net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> getMobEffect() {
            return effect;
        }

        @Override
        public void setupFog(final LegacyFogData fogData, final LivingEntity entity,
                final net.minecraft.world.effect.MobEffectInstance instance, final float partialTick, final float renderDistance) {
        }
    }

    public static LegacyMobEffectFogFunction priorityFogFunction(final Entity entity, final float partialTick) {
        if (entity instanceof final LivingEntity living) {
            if (EffectFog.BLINDNESS.isEnabled(living, partialTick)) {
                return EffectFog.BLINDNESS;
            }
            if (EffectFog.DARKNESS.isEnabled(living, partialTick)) {
                return EffectFog.DARKNESS;
            }
        }
        return null;
    }
}
