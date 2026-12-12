package com.afterburner.loader.legacy.runtime;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EntityBasedExplosionDamageCalculator;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

public class LegacyExplosion implements Explosion {
    private final Level level;
    private final Entity source;
    private final double x;
    private final double y;
    private final double z;
    private final float radius;
    private final boolean fire;
    private final Explosion.BlockInteraction blockInteraction;
    private final DamageSource damageSource;
    private final ExplosionDamageCalculator damageCalculator;
    private final ParticleOptions smallExplosionParticles;
    private final ParticleOptions largeExplosionParticles;
    private final Holder<SoundEvent> explosionSound;
    private final ObjectArrayList<BlockPos> toBlow = new ObjectArrayList<>();
    private final Map<Player, Vec3> hitPlayers = new HashMap<>();
    private ServerExplosion serverExplosion;
    private boolean exploded;
    private boolean startChecked;
    private boolean startCancelled;

    public LegacyExplosion(final Level level, final Entity source, final double x, final double y, final double z,
            final float radius, final boolean fire, final Explosion.BlockInteraction blockInteraction) {
        this(level, source, Explosion.getDefaultDamageSource(level, source), null, x, y, z, radius, fire,
                blockInteraction, ParticleTypes.EXPLOSION, ParticleTypes.EXPLOSION_EMITTER, SoundEvents.GENERIC_EXPLODE);
    }

    public LegacyExplosion(final Level level, final Entity source, final double x, final double y, final double z,
            final float radius, final boolean fire, final Explosion.BlockInteraction blockInteraction,
            final List<BlockPos> toBlow) {
        this(level, source, x, y, z, radius, fire, blockInteraction);
        if (toBlow != null) {
            this.toBlow.addAll(toBlow);
        }
    }

    public LegacyExplosion(final Level level, final Entity source, final double x, final double y, final double z,
            final float radius, final List<BlockPos> toBlow, final Explosion.BlockInteraction blockInteraction,
            final ParticleOptions smallExplosionParticles, final ParticleOptions largeExplosionParticles,
            final Holder<SoundEvent> explosionSound) {
        this(level, source, Explosion.getDefaultDamageSource(level, source), null, x, y, z, radius, false,
                blockInteraction, smallExplosionParticles, largeExplosionParticles, explosionSound);
        if (toBlow != null) {
            this.toBlow.addAll(toBlow);
        }
    }

    public LegacyExplosion(final Level level, final Entity source, final DamageSource damageSource,
            final ExplosionDamageCalculator damageCalculator, final double x, final double y, final double z,
            final float radius, final boolean fire, final Explosion.BlockInteraction blockInteraction,
            final ParticleOptions smallExplosionParticles, final ParticleOptions largeExplosionParticles,
            final Holder<SoundEvent> explosionSound) {
        this.level = level;
        this.source = source;
        this.x = x;
        this.y = y;
        this.z = z;
        this.radius = radius;
        this.fire = fire;
        this.blockInteraction = blockInteraction;
        this.damageSource = damageSource != null ? damageSource : level.damageSources().explosion(this);
        this.damageCalculator = damageCalculator != null ? damageCalculator : calculator(source);
        this.smallExplosionParticles = smallExplosionParticles;
        this.largeExplosionParticles = largeExplosionParticles;
        this.explosionSound = explosionSound;
    }

    static LegacyExplosion alreadyExploded(final Level level, final Entity source, final DamageSource damageSource,
            final ExplosionDamageCalculator damageCalculator, final double x, final double y, final double z,
            final float radius, final boolean fire, final Explosion.BlockInteraction blockInteraction,
            final ParticleOptions smallExplosionParticles, final ParticleOptions largeExplosionParticles,
            final Holder<SoundEvent> explosionSound) {
        final LegacyExplosion explosion = new LegacyExplosion(level, source, damageSource, damageCalculator, x, y, z,
                radius, fire, blockInteraction, smallExplosionParticles, largeExplosionParticles, explosionSound);
        explosion.exploded = true;
        return explosion;
    }

    private static ExplosionDamageCalculator calculator(final Entity source) {
        return source == null ? new ExplosionDamageCalculator() : new EntityBasedExplosionDamageCalculator(source);
    }

    private ServerExplosion serverExplosion() {
        if (this.serverExplosion == null && this.level instanceof ServerLevel server) {
            this.serverExplosion = new ServerExplosion(server, this.source, this.damageSource, this.damageCalculator,
                    center(), this.radius, this.fire, this.blockInteraction);
        }
        return this.serverExplosion;
    }

    boolean checkStart(final Level eventLevel) {
        if (this.startChecked) {
            return this.startCancelled;
        }
        this.startChecked = true;
        final ServerExplosion real = serverExplosion();
        if (real != null) {
            this.startCancelled = ForgeEventFactory.onExplosionStart(eventLevel, real);
        }
        return this.startCancelled;
    }

    public void explode() {
        if (this.exploded) {
            return;
        }
        this.exploded = true;
        if (this.startChecked && this.startCancelled) {
            return;
        }
        final ServerExplosion real = serverExplosion();
        if (real != null) {
            real.explode();
            this.hitPlayers.putAll(real.getHitPlayers());
        }
    }

    public void finalizeExplosion(final boolean spawnParticles) {
    }

    public List<BlockPos> getToBlow() {
        return this.toBlow;
    }

    public void clearToBlow() {
        this.toBlow.clear();
    }

    public Map<Player, Vec3> getHitPlayers() {
        return this.hitPlayers;
    }

    public boolean interactsWithBlocks() {
        return this.blockInteraction != Explosion.BlockInteraction.KEEP;
    }

    public ParticleOptions getSmallExplosionParticles() {
        return this.smallExplosionParticles;
    }

    public ParticleOptions getLargeExplosionParticles() {
        return this.largeExplosionParticles;
    }

    public Holder<SoundEvent> getExplosionSound() {
        return this.explosionSound;
    }

    @Override
    public ServerLevel level() {
        return this.level instanceof ServerLevel server ? server : null;
    }

    @Override
    public Explosion.BlockInteraction getBlockInteraction() {
        return this.blockInteraction;
    }

    @Override
    public LivingEntity getIndirectSourceEntity() {
        return Explosion.getIndirectSourceEntity(this.source);
    }

    @Override
    public Entity getDirectSourceEntity() {
        return this.source;
    }

    @Override
    public float radius() {
        return this.radius;
    }

    @Override
    public Vec3 center() {
        return new Vec3(this.x, this.y, this.z);
    }

    @Override
    public boolean canTriggerBlocks() {
        if (this.blockInteraction != Explosion.BlockInteraction.TRIGGER_BLOCK || this.level.isClientSide()) {
            return false;
        }
        if (this.source != null && this.source.getType() == EntityTypes.BREEZE_WIND_CHARGE) {
            return this.level instanceof ServerLevel server
                    && Boolean.TRUE.equals(server.getGameRules().get(GameRules.MOB_GRIEFING));
        }
        return true;
    }

    @Override
    public boolean shouldAffectBlocklikeEntities() {
        return this.blockInteraction.shouldAffectBlocklikeEntities();
    }

    Level legacyLevel() {
        return this.level;
    }

    ObjectArrayList<BlockPos> legacyToBlow() {
        return this.toBlow;
    }

    DamageSource legacyDamageSource() {
        return this.damageSource;
    }

    ExplosionDamageCalculator legacyDamageCalculator() {
        return this.damageCalculator;
    }

    ServerExplosion legacyServerExplosion() {
        return this.serverExplosion;
    }
}
