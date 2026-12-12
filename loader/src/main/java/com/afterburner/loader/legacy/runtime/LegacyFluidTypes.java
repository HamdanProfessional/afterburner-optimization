package com.afterburner.loader.legacy.runtime;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;

public final class LegacyFluidTypes {
    private static final ClassValue<Map<String, Method>> METHODS = new ClassValue<>() {
        @Override
        protected Map<String, Method> computeValue(final Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };

    private LegacyFluidTypes() {
    }

    public static int getTintColor(final IClientFluidTypeExtensions self) {
        return intCall(self, "getTintColor", new Class<?>[0], -1);
    }

    public static int getTintColor(final IClientFluidTypeExtensions self, final FluidState state,
            final BlockAndTintGetter level, final BlockPos pos) {
        final Object direct = call(self, "getTintColor",
                new Class<?>[] {FluidState.class, BlockAndTintGetter.class, BlockPos.class}, state, level, pos);
        return direct instanceof Number number ? number.intValue() : getTintColor(self);
    }

    public static Identifier getStillTexture(final IClientFluidTypeExtensions self) {
        return textureCall(self, "getStillTexture", new Class<?>[0]);
    }

    public static Identifier getStillTexture(final IClientFluidTypeExtensions self, final FluidState state,
            final BlockAndTintGetter level, final BlockPos pos) {
        final Object direct = call(self, "getStillTexture",
                new Class<?>[] {FluidState.class, BlockAndTintGetter.class, BlockPos.class}, state, level, pos);
        return direct instanceof Identifier id ? id : getStillTexture(self);
    }

    public static Identifier getFlowingTexture(final IClientFluidTypeExtensions self) {
        return textureCall(self, "getFlowingTexture", new Class<?>[0]);
    }

    public static Identifier getFlowingTexture(final IClientFluidTypeExtensions self, final FluidState state,
            final BlockAndTintGetter level, final BlockPos pos) {
        final Object direct = call(self, "getFlowingTexture",
                new Class<?>[] {FluidState.class, BlockAndTintGetter.class, BlockPos.class}, state, level, pos);
        return direct instanceof Identifier id ? id : getFlowingTexture(self);
    }

    public static Identifier getOverlayTexture(final IClientFluidTypeExtensions self) {
        return textureCall(self, "getOverlayTexture", new Class<?>[0]);
    }

    public static Identifier getOverlayTexture(final IClientFluidTypeExtensions self, final FluidState state,
            final BlockAndTintGetter level, final BlockPos pos) {
        final Object direct = call(self, "getOverlayTexture",
                new Class<?>[] {FluidState.class, BlockAndTintGetter.class, BlockPos.class}, state, level, pos);
        return direct instanceof Identifier id ? id : getOverlayTexture(self);
    }

    public static void renderOverlay(final IClientFluidTypeExtensions self, final Minecraft minecraft, final PoseStack pose) {
        call(self, "renderOverlay", new Class<?>[] {Minecraft.class, PoseStack.class}, minecraft, pose);
    }

    private static int intCall(final IClientFluidTypeExtensions self, final String name, final Class<?>[] params,
            final int fallback, final Object... args) {
        final Object direct = call(self, name, params, args);
        return direct instanceof Number number ? number.intValue() : fallback;
    }

    private static Identifier textureCall(final IClientFluidTypeExtensions self, final String name, final Class<?>[] params,
            final Object... args) {
        final Object direct = call(self, name, params, args);
        return direct instanceof Identifier id ? id : null;
    }

    private static Object call(final Object self, final String name, final Class<?>[] params, final Object... args) {
        if (self == null) {
            return null;
        }
        try {
            final Map<String, Method> methods = METHODS.get(self.getClass());
            final String key = name + Arrays.toString(params);
            Method method = methods.get(key);
            if (method == null) {
                method = self.getClass().getMethod(name, params);
                method.setAccessible(true);
                methods.put(key, method);
            }
            return method.invoke(self, args);
        } catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }
}
