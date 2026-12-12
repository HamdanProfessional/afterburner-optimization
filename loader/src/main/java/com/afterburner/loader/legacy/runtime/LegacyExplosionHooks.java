package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

public final class LegacyExplosionHooks {
    private LegacyExplosionHooks() {
    }

    public static Explosion newExplosion(final Level level, final Entity source, final double x, final double y,
            final double z, final float radius, final boolean fire,
            final Explosion.BlockInteraction blockInteraction) {
        return new LegacyExplosion(level, source, x, y, z, radius, fire, blockInteraction);
    }

    public static Explosion newExplosion(final Level level, final Entity source, final double x, final double y,
            final double z, final float radius, final boolean fire,
            final Explosion.BlockInteraction blockInteraction, final List<BlockPos> toBlow) {
        return new LegacyExplosion(level, source, x, y, z, radius, fire, blockInteraction, toBlow);
    }

    public static Explosion newExplosion(final Level level, final Entity source, final double x, final double y,
            final double z, final float radius, final List<BlockPos> toBlow,
            final Explosion.BlockInteraction blockInteraction, final ParticleOptions smallExplosionParticles,
            final ParticleOptions largeExplosionParticles, final Holder<SoundEvent> explosionSound) {
        return new LegacyExplosion(level, source, x, y, z, radius, toBlow, blockInteraction, smallExplosionParticles,
                largeExplosionParticles, explosionSound);
    }

    public static Explosion newExplosion(final Level level, final Entity source, final DamageSource damageSource,
            final ExplosionDamageCalculator damageCalculator, final double x, final double y, final double z,
            final float radius, final boolean fire, final Explosion.BlockInteraction blockInteraction,
            final ParticleOptions smallExplosionParticles, final ParticleOptions largeExplosionParticles,
            final Holder<SoundEvent> explosionSound) {
        return new LegacyExplosion(level, source, damageSource, damageCalculator, x, y, z, radius, fire,
                blockInteraction, smallExplosionParticles, largeExplosionParticles, explosionSound);
    }

    public static void explode(final Explosion explosion) {
        if (explosion instanceof LegacyExplosion legacy) {
            legacy.explode();
        } else if (explosion instanceof ServerExplosion server) {
            server.explode();
        }
    }

    public static void finalizeExplosion(final Explosion explosion, final boolean spawnParticles) {
        if (explosion instanceof LegacyExplosion legacy) {
            legacy.finalizeExplosion(spawnParticles);
        }
    }

    public static List<BlockPos> getToBlow(final Explosion explosion) {
        return explosion instanceof LegacyExplosion legacy ? legacy.getToBlow() : new ObjectArrayList<>();
    }

    public static void clearToBlow(final Explosion explosion) {
        if (explosion instanceof LegacyExplosion legacy) {
            legacy.clearToBlow();
        }
    }

    public static Map<Player, Vec3> getHitPlayers(final Explosion explosion) {
        if (explosion instanceof LegacyExplosion legacy) {
            return legacy.getHitPlayers();
        }
        return explosion instanceof ServerExplosion server ? server.getHitPlayers() : Map.of();
    }

    public static boolean interactsWithBlocks(final Explosion explosion) {
        return explosion instanceof LegacyExplosion legacy ? legacy.interactsWithBlocks()
                : explosion.getBlockInteraction() != Explosion.BlockInteraction.KEEP;
    }

    public static ParticleOptions getSmallExplosionParticles(final Explosion explosion) {
        return explosion instanceof LegacyExplosion legacy ? legacy.getSmallExplosionParticles()
                : ParticleTypes.EXPLOSION;
    }

    public static ParticleOptions getLargeExplosionParticles(final Explosion explosion) {
        return explosion instanceof LegacyExplosion legacy ? legacy.getLargeExplosionParticles()
                : ParticleTypes.EXPLOSION_EMITTER;
    }

    public static Holder<SoundEvent> getExplosionSound(final Explosion explosion) {
        return explosion instanceof LegacyExplosion legacy ? legacy.getExplosionSound() : SoundEvents.GENERIC_EXPLODE;
    }

    public static float getSeenPercent(final Vec3 center, final Entity entity) {
        return ServerExplosion.getSeenPercent(center, entity);
    }

    public static LivingEntity getIndirectSourceEntity(final Entity source) {
        return Explosion.getIndirectSourceEntity(source);
    }

    public static Level level(final Explosion explosion) {
        return explosion instanceof LegacyExplosion legacy ? legacy.legacyLevel() : explosion.level();
    }

    public static double x(final Explosion explosion) {
        return explosion.center().x;
    }

    public static double y(final Explosion explosion) {
        return explosion.center().y;
    }

    public static double z(final Explosion explosion) {
        return explosion.center().z;
    }

    public static float radius(final Explosion explosion) {
        return explosion.radius();
    }

    public static Entity source(final Explosion explosion) {
        return explosion.getDirectSourceEntity();
    }

    public static DamageSource damageSource(final Explosion explosion) {
        if (explosion instanceof LegacyExplosion legacy) {
            return legacy.legacyDamageSource();
        }
        return explosion instanceof ServerExplosion server ? server.getDamageSource() : null;
    }

    public static ExplosionDamageCalculator damageCalculator(final Explosion explosion) {
        return explosion instanceof LegacyExplosion legacy ? legacy.legacyDamageCalculator() : null;
    }

    public static Explosion.BlockInteraction blockInteraction(final Explosion explosion) {
        return explosion.getBlockInteraction();
    }

    public static ParticleOptions smallExplosionParticles(final Explosion explosion) {
        return getSmallExplosionParticles(explosion);
    }

    public static ParticleOptions largeExplosionParticles(final Explosion explosion) {
        return getLargeExplosionParticles(explosion);
    }

    public static Holder<SoundEvent> explosionSound(final Explosion explosion) {
        return getExplosionSound(explosion);
    }

    public static ObjectArrayList<BlockPos> toBlow(final Explosion explosion) {
        return explosion instanceof LegacyExplosion legacy ? legacy.legacyToBlow() : new ObjectArrayList<>();
    }

    public static Map<Player, Vec3> hitPlayers(final Explosion explosion) {
        return getHitPlayers(explosion);
    }

    public static Explosion explode(final Level level, final Entity source, final double x, final double y,
            final double z, final float radius, final Level.ExplosionInteraction interaction) {
        level.explode(source, x, y, z, radius, interaction);
        return view(level, source, null, null, x, y, z, radius, false, interaction);
    }

    public static Explosion explode(final Level level, final Entity source, final double x, final double y,
            final double z, final float radius, final boolean fire, final Level.ExplosionInteraction interaction) {
        level.explode(source, x, y, z, radius, fire, interaction);
        return view(level, source, null, null, x, y, z, radius, fire, interaction);
    }

    public static Explosion explode(final Level level, final Entity source, final DamageSource damageSource,
            final ExplosionDamageCalculator damageCalculator, final Vec3 center, final float radius,
            final boolean fire, final Level.ExplosionInteraction interaction) {
        level.explode(source, damageSource, damageCalculator, center, radius, fire, interaction);
        return view(level, source, damageSource, damageCalculator, center.x, center.y, center.z, radius, fire,
                interaction);
    }

    public static Explosion explode(final Level level, final Entity source, final DamageSource damageSource,
            final ExplosionDamageCalculator damageCalculator, final double x, final double y, final double z,
            final float radius, final boolean fire, final Level.ExplosionInteraction interaction) {
        level.explode(source, damageSource, damageCalculator, x, y, z, radius, fire, interaction);
        return view(level, source, damageSource, damageCalculator, x, y, z, radius, fire, interaction);
    }

    public static Explosion explode(final Level level, final Entity source, final DamageSource damageSource,
            final ExplosionDamageCalculator damageCalculator, final double x, final double y, final double z,
            final float radius, final boolean fire, final Level.ExplosionInteraction interaction,
            final ParticleOptions smallExplosionParticles, final ParticleOptions largeExplosionParticles,
            final Holder<SoundEvent> explosionSound) {
        level.explode(source, damageSource, damageCalculator, x, y, z, radius, fire, interaction,
                smallExplosionParticles, largeExplosionParticles, WeightedList.of(), explosionSound);
        return LegacyExplosion.alreadyExploded(level, source, damageSource, damageCalculator, x, y, z, radius, fire,
                blockInteraction(interaction), smallExplosionParticles, largeExplosionParticles, explosionSound);
    }

    private static Explosion view(final Level level, final Entity source, final DamageSource damageSource,
            final ExplosionDamageCalculator damageCalculator, final double x, final double y, final double z,
            final float radius, final boolean fire, final Level.ExplosionInteraction interaction) {
        return LegacyExplosion.alreadyExploded(level, source, damageSource, damageCalculator, x, y, z, radius, fire,
                blockInteraction(interaction), ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER,
                SoundEvents.GENERIC_EXPLODE);
    }

    private static Explosion.BlockInteraction blockInteraction(final Level.ExplosionInteraction interaction) {
        return switch (interaction) {
            case NONE -> Explosion.BlockInteraction.KEEP;
            case TRIGGER -> Explosion.BlockInteraction.TRIGGER_BLOCK;
            default -> Explosion.BlockInteraction.DESTROY;
        };
    }

    public static boolean onExplosionStart(final Level level, final Explosion explosion) {
        if (explosion instanceof LegacyExplosion legacy) {
            return legacy.checkStart(level);
        }
        return explosion instanceof ServerExplosion server && ForgeEventFactory.onExplosionStart(level, server);
    }

    public static void onExplosionDetonate(final Level level, final Explosion explosion, final List<Entity> entities,
            final double diameter) {
        final ServerExplosion real = explosion instanceof ServerExplosion server ? server
                : explosion instanceof LegacyExplosion legacy ? legacy.legacyServerExplosion() : null;
        if (real != null) {
            ForgeEventFactory.onExplosionDetonate(level, real, List.of(), entities, diameter);
        }
    }
}
