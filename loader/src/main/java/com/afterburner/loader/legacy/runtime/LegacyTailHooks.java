package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.OptionalLong;
import java.util.function.Supplier;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;

import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.storage.WorldData;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class LegacyTailHooks {
    private LegacyTailHooks() {
    }

    public static float levelShade(final Object level, final Direction direction, final boolean shade) {
        if (!shade) {
            return 1.0F;
        }
        final CardinalLighting lighting = level instanceof final Level world
                && world.dimensionType().cardinalLightType() == CardinalLighting.Type.NETHER
                ? CardinalLighting.NETHER : CardinalLighting.DEFAULT;
        return lighting.byFace(direction);
    }

    public static int orbValue(final ExperienceOrb orb) {
        return orb.getValue();
    }

    public static void setOrbValue(final ExperienceOrb orb, final int value) {
        final MethodHandle setter = OrbValue.SETTER;
        if (setter != null) {
            try {
                setter.invokeExact(orb, value);
            } catch (final Throwable e) {
            }
        }
    }

    private static final class OrbValue {
        private static final MethodHandle SETTER = find();

        private static MethodHandle find() {
            try {
                return MethodHandles.privateLookupIn(ExperienceOrb.class, MethodHandles.lookup())
                        .findVirtual(ExperienceOrb.class, "setValue", MethodType.methodType(void.class, int.class));
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    public static <A> Codec<A> unitCodec(final A value) {
        return unitCodec(() -> value);
    }

    public static <A> Codec<A> unitCodec(final Supplier<A> value) {
        return new Codec<>() {
            @Override
            public <T> DataResult<Pair<A, T>> decode(final DynamicOps<T> ops, final T input) {
                return DataResult.success(Pair.of(value.get(), input));
            }

            @Override
            public <T> DataResult<T> encode(final A input, final DynamicOps<T> ops, final T prefix) {
                return ops.mapBuilder().build(prefix);
            }

            @Override
            public String toString() {
                return "Unit[" + value.get() + "]";
            }
        };
    }

    public static WorldOptions worldGenOptions(final WorldData data) {
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.getWorldGenSettings().options() : WorldOptions.DEMO_OPTIONS;
    }

    public static Identifier effectsLocation(final DimensionType type) {
        return switch (type.skybox()) {
            case OVERWORLD -> Identifier.withDefaultNamespace("overworld");
            case END -> Identifier.withDefaultNamespace("the_end");
            default -> Identifier.withDefaultNamespace("the_nether");
        };
    }

    public static OptionalLong fixedTime(final DimensionType type) {
        if (!type.hasFixedTime()) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(type.skybox() == DimensionType.Skybox.END ? 6000L : 18000L);
    }

    public static float timeOfDay(final DimensionType type, final long dayTime) {
        final double time = Mth.frac(fixedTime(type).orElse(dayTime) / 24000.0 - 0.25);
        final double smooth = 0.5 - Math.cos(time * Math.PI) / 2.0;
        return (float) (time * 2.0 + smooth) / 3.0F;
    }

    public static ItemStack createItemStack(final ItemInput input, final int count, final boolean allowOversized)
            throws CommandSyntaxException {
        return input.createItemStack(count);
    }

    public static SimpleParticleType dragonBreath() {
        return ParticleTypes.REVERSE_PORTAL;
    }

    public static MapCodec<ShapedRecipe> shapedCodec() {
        return ShapedRecipe.MAP_CODEC;
    }

    public static StreamCodec<RegistryFriendlyByteBuf, ShapedRecipe> shapedStreamCodec() {
        return ShapedRecipe.STREAM_CODEC;
    }

    public static RecipeSerializer<ShapedRecipe> newShapedSerializer() {
        return ShapedRecipe.SERIALIZER;
    }

    public static MapCodec<ShapelessRecipe> shapelessCodec() {
        return ShapelessRecipe.MAP_CODEC;
    }

    public static StreamCodec<RegistryFriendlyByteBuf, ShapelessRecipe> shapelessStreamCodec() {
        return ShapelessRecipe.STREAM_CODEC;
    }

    public static RecipeSerializer<ShapelessRecipe> newShapelessSerializer() {
        return ShapelessRecipe.SERIALIZER;
    }

    public static DataComponentType<?> fireResistant() {
        return DataComponents.DAMAGE_RESISTANT;
    }
}
