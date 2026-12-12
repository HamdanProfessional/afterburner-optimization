package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributeReader;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.storage.LevelData;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class LegacyLevelHooks {
    private static final Map<Level, WorldBorder> BORDERS = Collections.synchronizedMap(new WeakHashMap<>());

    private LegacyLevelHooks() {
    }

    public static int seaLevel(final Level self) {
        return 63;
    }

    public static WorldBorder worldBorder(final Level self) {
        return BORDERS.computeIfAbsent(self, level -> new WorldBorder());
    }

    public static WorldBorder collisionWorldBorder(final net.minecraft.world.level.CollisionGetter self) {
        return self instanceof Level level ? worldBorder(level) : new WorldBorder();
    }

    public static Collection<net.minecraft.world.entity.boss.enderdragon.EnderDragonPart> dragonParts(final Level self) {
        return List.of();
    }

    public static RecipeAccess recipeAccess(final Level self, final MethodHandle getRecipeManager) {
        try {
            return (RecipeAccess) getRecipeManager.invoke(self);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    public static ClockManager clockManager(final Level self) {
        final Level real = realLevel(self);
        return real == null ? null : real.clockManager();
    }

    public static EnvironmentAttributeSystem environmentAttributes(final Level self) {
        final Level real = realLevel(self);
        return real == null ? null : real.environmentAttributes();
    }

    public static EnvironmentAttributeReader readerAttributes(final LevelReader self) {
        final Level real = realLevel(self instanceof Level level ? level : null);
        return real == null ? null : real.environmentAttributes();
    }

    public static LevelData.RespawnData respawnData(final Level self) {
        final Level real = realLevel(self);
        return real == null ? LevelData.RespawnData.DEFAULT : real.getRespawnData();
    }

    public static void setRespawnData(final Level self, final LevelData.RespawnData data) {
    }

    public static void explode(final Level self, final Entity source, final net.minecraft.world.damagesource.DamageSource damage,
            final net.minecraft.world.level.ExplosionDamageCalculator calculator, final double x, final double y, final double z,
            final float radius, final boolean fire, final Level.ExplosionInteraction interaction,
            final net.minecraft.core.particles.ParticleOptions small, final net.minecraft.core.particles.ParticleOptions large,
            final net.minecraft.util.random.WeightedList<?> blockParticles, final net.minecraft.core.Holder<?> sound) {
    }

    static Level realLevel(final Level self) {
        if (self == null || self.isClientSide()) {
            final Level client = clientLevel();
            if (client != null && client != self) {
                return client;
            }
        }
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            final ServerLevel same = self == null ? null : server.getLevel(self.dimension());
            return same != null && same != self ? same : server.overworld();
        }
        final Level client = clientLevel();
        return client != self ? client : null;
    }

    private static Level clientLevel() {
        try {
            return LegacyClient.level();
        } catch (final LinkageError e) {
            return null;
        }
    }

    public static net.minecraft.world.level.GameType playerGameMode(final net.minecraft.world.entity.player.Player self) {
        if (self.isSpectator()) {
            return net.minecraft.world.level.GameType.SPECTATOR;
        }
        return self.isCreative() ? net.minecraft.world.level.GameType.CREATIVE : net.minecraft.world.level.GameType.SURVIVAL;
    }

    public static DataComponentMap holderComponents(final net.minecraft.core.Holder<?> self) {
        return DataComponentMap.EMPTY;
    }

    public static boolean holderComponentsBound(final net.minecraft.core.Holder<?> self) {
        return true;
    }

    public static Set<?> requiredMemories(final net.minecraft.world.entity.ai.behavior.BehaviorControl<?> self) {
        return Set.of();
    }

    public static void addToTooltip(final TooltipProvider self, final Item.TooltipContext context, final Consumer<Component> lines,
            final TooltipFlag flag, final DataComponentGetter components, final MethodHandle old) {
        try {
            old.invoke(self, context, lines, flag);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    public static long angerEndTime(final NeutralMob self, final MethodHandle remaining) {
        final int ticks = (Integer) invoke(remaining, self);
        return ticks <= 0 ? NeutralMob.NO_ANGER_END_TIME : gameTime(self) + ticks;
    }

    public static void setAngerEndTime(final NeutralMob self, final long endTime, final MethodHandle setRemaining) {
        final int ticks = endTime == NeutralMob.NO_ANGER_END_TIME ? 0
                : (int) Math.max(0L, Math.min(Integer.MAX_VALUE, endTime - gameTime(self)));
        invokeVoid(setRemaining, self, ticks);
    }

    public static EntityReference<LivingEntity> angerTarget(final NeutralMob self, final MethodHandle old) {
        final UUID target = (UUID) invoke(old, self);
        return target == null ? null : EntityReference.of(target);
    }

    public static void setAngerTarget(final NeutralMob self, final EntityReference<LivingEntity> target, final MethodHandle old) {
        invokeVoid(old, self, target == null ? null : target.getUUID());
    }

    private static long gameTime(final NeutralMob self) {
        return self instanceof Entity entity ? entity.level().getGameTime() : 0L;
    }

    private static Object invoke(final MethodHandle handle, final Object self) {
        try {
            return (Object) handle.invoke(self);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    private static void invokeVoid(final MethodHandle handle, final Object self, final Object arg) {
        try {
            handle.invoke(self, arg);
        } catch (final RuntimeException | Error e) {
            throw e;
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }
}
