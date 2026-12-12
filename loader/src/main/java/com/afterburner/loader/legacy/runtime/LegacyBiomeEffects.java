package com.afterburner.loader.legacy.runtime;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import com.google.common.collect.MapMaker;
import net.minecraft.world.attribute.AmbientParticle;
import net.minecraft.world.level.biome.BiomeSpecialEffects;

public final class LegacyBiomeEffects {
    public static final int FOG = 0xC0D8FF;
    public static final int WATER_FOG = 0x050533;
    public static final int SKY = 0x78A7FF;

    private static final Map<Object, Extra> EXTRA = new MapMaker().weakKeys().makeMap();
    private static final Extra NONE = new Extra();

    private LegacyBiomeEffects() {
    }

    private static final class Extra {
        volatile OptionalInt fog = OptionalInt.empty();
        volatile OptionalInt sky = OptionalInt.empty();
        volatile OptionalInt waterFog = OptionalInt.empty();
        volatile Optional<?> particle = Optional.empty();
        volatile Optional<?> loopSound = Optional.empty();
        volatile Optional<?> moodSound = Optional.empty();
        volatile Optional<?> additionsSound = Optional.empty();
        volatile Optional<?> music = Optional.empty();
    }

    private static Extra extra(final Object owner) {
        return EXTRA.computeIfAbsent(owner, key -> new Extra());
    }

    private static Extra peek(final Object owner) {
        final Extra extra = EXTRA.get(owner);
        return extra == null ? NONE : extra;
    }

    private static Optional<?> orEmpty(final Optional<?> value) {
        return value == null ? Optional.empty() : value;
    }

    static void setFog(final Object builder, final int color) {
        extra(builder).fog = OptionalInt.of(color);
    }

    static void setSky(final Object builder, final int color) {
        extra(builder).sky = OptionalInt.of(color);
    }

    static void setWaterFog(final Object builder, final int color) {
        extra(builder).waterFog = OptionalInt.of(color);
    }

    static void setLoopSound(final Object builder, final Object sound) {
        extra(builder).loopSound = Optional.ofNullable(sound);
    }

    static void setMoodSound(final Object builder, final Object settings) {
        extra(builder).moodSound = Optional.ofNullable(settings);
    }

    static void setAdditionsSound(final Object builder, final Object settings) {
        extra(builder).additionsSound = Optional.ofNullable(settings);
    }

    static void setMusic(final Object builder, final Object music) {
        extra(builder).music = Optional.ofNullable(music);
    }

    public static BiomeSpecialEffects.Builder ambientParticle(final BiomeSpecialEffects.Builder self, final AmbientParticle particle) {
        extra(self).particle = Optional.ofNullable(particle);
        return self;
    }

    public static OptionalInt builderFog(final BiomeSpecialEffects.Builder self) {
        return peek(self).fog;
    }

    public static OptionalInt builderSky(final BiomeSpecialEffects.Builder self) {
        return peek(self).sky;
    }

    public static OptionalInt builderWaterFog(final BiomeSpecialEffects.Builder self) {
        return peek(self).waterFog;
    }

    @SuppressWarnings("rawtypes")
    public static Optional builderParticle(final BiomeSpecialEffects.Builder self) {
        return peek(self).particle;
    }

    @SuppressWarnings("rawtypes")
    public static Optional builderLoopSound(final BiomeSpecialEffects.Builder self) {
        return peek(self).loopSound;
    }

    @SuppressWarnings("rawtypes")
    public static Optional builderMoodSound(final BiomeSpecialEffects.Builder self) {
        return peek(self).moodSound;
    }

    @SuppressWarnings("rawtypes")
    public static Optional builderAdditionsSound(final BiomeSpecialEffects.Builder self) {
        return peek(self).additionsSound;
    }

    @SuppressWarnings("rawtypes")
    public static Optional builderMusic(final BiomeSpecialEffects.Builder self) {
        return peek(self).music;
    }

    @SuppressWarnings("rawtypes")
    public static void putBuilderParticle(final BiomeSpecialEffects.Builder self, final Optional value) {
        extra(self).particle = orEmpty(value);
    }

    @SuppressWarnings("rawtypes")
    public static void putBuilderLoopSound(final BiomeSpecialEffects.Builder self, final Optional value) {
        extra(self).loopSound = orEmpty(value);
    }

    @SuppressWarnings("rawtypes")
    public static void putBuilderMoodSound(final BiomeSpecialEffects.Builder self, final Optional value) {
        extra(self).moodSound = orEmpty(value);
    }

    @SuppressWarnings("rawtypes")
    public static void putBuilderAdditionsSound(final BiomeSpecialEffects.Builder self, final Optional value) {
        extra(self).additionsSound = orEmpty(value);
    }

    @SuppressWarnings("rawtypes")
    public static void putBuilderMusic(final BiomeSpecialEffects.Builder self, final Optional value) {
        extra(self).music = orEmpty(value);
    }

    public static int fogColor(final BiomeSpecialEffects.Builder self) {
        return peek(self).fog.orElse(FOG);
    }

    public static int skyColor(final BiomeSpecialEffects.Builder self) {
        return peek(self).sky.orElse(SKY);
    }

    public static int waterFogColor(final BiomeSpecialEffects.Builder self) {
        return peek(self).waterFog.orElse(WATER_FOG);
    }

    public static int effectsFog(final BiomeSpecialEffects self) {
        return peek(self).fog.orElse(FOG);
    }

    public static int effectsSky(final BiomeSpecialEffects self) {
        return peek(self).sky.orElse(SKY);
    }

    public static int effectsWaterFog(final BiomeSpecialEffects self) {
        return peek(self).waterFog.orElse(WATER_FOG);
    }

    @SuppressWarnings("rawtypes")
    public static Optional effectsParticle(final BiomeSpecialEffects self) {
        return peek(self).particle;
    }

    @SuppressWarnings("rawtypes")
    public static Optional effectsLoopSound(final BiomeSpecialEffects self) {
        return peek(self).loopSound;
    }

    @SuppressWarnings("rawtypes")
    public static Optional effectsMoodSound(final BiomeSpecialEffects self) {
        return peek(self).moodSound;
    }

    @SuppressWarnings("rawtypes")
    public static Optional effectsAdditionsSound(final BiomeSpecialEffects self) {
        return peek(self).additionsSound;
    }

    @SuppressWarnings("rawtypes")
    public static Optional effectsMusic(final BiomeSpecialEffects self) {
        return peek(self).music;
    }

    public static void putEffectsFog(final BiomeSpecialEffects self, final int color) {
        extra(self).fog = OptionalInt.of(color);
    }

    public static void putEffectsSky(final BiomeSpecialEffects self, final int color) {
        extra(self).sky = OptionalInt.of(color);
    }

    public static void putEffectsWaterFog(final BiomeSpecialEffects self, final int color) {
        extra(self).waterFog = OptionalInt.of(color);
    }

    @SuppressWarnings("rawtypes")
    public static void putEffectsParticle(final BiomeSpecialEffects self, final Optional value) {
        extra(self).particle = orEmpty(value);
    }

    @SuppressWarnings("rawtypes")
    public static void putEffectsLoopSound(final BiomeSpecialEffects self, final Optional value) {
        extra(self).loopSound = orEmpty(value);
    }

    @SuppressWarnings("rawtypes")
    public static void putEffectsMoodSound(final BiomeSpecialEffects self, final Optional value) {
        extra(self).moodSound = orEmpty(value);
    }

    @SuppressWarnings("rawtypes")
    public static void putEffectsAdditionsSound(final BiomeSpecialEffects self, final Optional value) {
        extra(self).additionsSound = orEmpty(value);
    }

    @SuppressWarnings("rawtypes")
    public static void putEffectsMusic(final BiomeSpecialEffects self, final Optional value) {
        extra(self).music = orEmpty(value);
    }
}
