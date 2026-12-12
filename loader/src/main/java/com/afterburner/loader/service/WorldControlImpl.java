package com.afterburner.loader.service;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.api.world.WorldControl;
import com.afterburner.loader.content.ContentManager;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.function.Supplier;

public final class WorldControlImpl implements WorldControl {
    private static volatile Supplier<@Nullable Level> clientLevel = () -> null;

    private final Supplier<@Nullable MinecraftServer> server;

    public WorldControlImpl(final Supplier<@Nullable MinecraftServer> server) {
        this.server = server;
    }

    public static void setClientLevel(final Supplier<@Nullable Level> supplier) {
        clientLevel = supplier;
    }

    private @Nullable Level readLevel() {
        final MinecraftServer current = server.get();
        return current != null ? current.overworld() : clientLevel.get();
    }

    @Override
    public boolean isAvailable() {
        return server.get() != null;
    }

    @Override
    public void clearWeather(final int durationTicks) {
        final MinecraftServer current = server.get();
        if (current != null) {
            current.setWeatherParameters(Math.max(1, durationTicks), 0, false, false);
        }
    }

    @Override
    public void rain(final int durationTicks) {
        final MinecraftServer current = server.get();
        if (current != null) {
            current.setWeatherParameters(0, Math.max(1, durationTicks), true, false);
        }
    }

    @Override
    public void thunder(final int durationTicks) {
        final MinecraftServer current = server.get();
        if (current != null) {
            current.setWeatherParameters(0, Math.max(1, durationTicks), true, true);
        }
    }

    @Override
    public boolean isRaining() {
        final Level level = readLevel();
        return level != null && level.isRaining();
    }

    @Override
    public boolean isThundering() {
        final Level level = readLevel();
        return level != null && level.isThundering();
    }

    @Override
    public long time() {
        final Level level = readLevel();
        return level == null ? 0L : level.getDefaultClockTime();
    }

    @Override
    public long timeOfDay() {
        return Math.floorMod(time(), 24000L);
    }

    @Override
    public void setTime(final long ticks) {
        silent("time set " + Math.max(0L, Math.min(Integer.MAX_VALUE, ticks)));
    }

    @Override
    public void addTime(final long ticks) {
        silent("time add " + Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, ticks)));
    }

    private @Nullable ServerTickRateManager ticks() {
        final MinecraftServer current = server.get();
        return current == null ? null : current.tickRateManager();
    }

    @Override
    public float tickRate() {
        final Level level = readLevel();
        return level == null ? 20.0F : level.tickRateManager().tickrate();
    }

    @Override
    public void setTickRate(final float ticksPerSecond) {
        final ServerTickRateManager ticks = ticks();
        if (ticks != null) {
            ticks.setTickRate(Math.max(1.0F, Math.min(10000.0F, ticksPerSecond)));
        }
    }

    @Override
    public boolean isFrozen() {
        final Level level = readLevel();
        return level != null && level.tickRateManager().isFrozen();
    }

    @Override
    public void freeze(final boolean frozen) {
        final ServerTickRateManager ticks = ticks();
        if (ticks != null) {
            ticks.setFrozen(frozen);
        }
    }

    @Override
    public void step(final int count) {
        final ServerTickRateManager ticks = ticks();
        if (ticks != null) {
            ticks.stepGameIfPaused(Math.max(1, count));
        }
    }

    @Override
    public void sprint(final int count) {
        final ServerTickRateManager ticks = ticks();
        if (ticks != null) {
            ticks.requestGameToSprint(Math.max(1, count));
        }
    }

    @Override
    public boolean setGameRule(final String rule, final String value) {
        return silent("gamerule " + rule + " " + value) > 0;
    }

    private int silent(final String command) {
        final MinecraftServer current = server.get();
        return current == null ? 0 : execute(current.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private int execute(final CommandSourceStack source, final String command) {
        final MinecraftServer current = server.get();
        if (current == null) {
            return 0;
        }
        final int[] result = {0};
        final CommandSourceStack withCallback = source.withCallback((success, value) -> result[0] = success ? Math.max(1, value) : 0);
        final String line = command.startsWith("/") ? command.substring(1) : command;
        final Object outer = COMMAND_CONTEXT == null ? null : COMMAND_CONTEXT.get();
        if (outer != null) {
            COMMAND_CONTEXT.set(null);
        }
        try {
            current.getCommands().performPrefixedCommand(withCallback, line);
        } finally {
            if (outer != null) {
                COMMAND_CONTEXT.set(outer);
            }
        }
        return result[0];
    }

    private static final @Nullable ThreadLocal<Object> COMMAND_CONTEXT = commandContext();

    @SuppressWarnings("unchecked")
    private static @Nullable ThreadLocal<Object> commandContext() {
        try {
            final Field field = Commands.class.getDeclaredField("CURRENT_EXECUTION_CONTEXT");
            field.setAccessible(true);
            return (ThreadLocal<Object>) field.get(null);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            AfterburnerLoader.LOGGER.warn("Cannot reach the command execution context; world commands run from "
                    + "inside another command will finish after it", e);
            return null;
        }
    }

    @Override
    public int runCommand(final String command) {
        final MinecraftServer current = server.get();
        return current == null ? 0 : execute(current.createCommandSourceStack(), command);
    }

    @Override
    public int runCommandAs(final ServerPlayer player, final String command) {
        return execute(player.createCommandSourceStack(), command);
    }

    private @Nullable AdvancementHolder advancement(final String id) {
        final Identifier parsed = Identifier.tryParse(id);
        final MinecraftServer current = server.get();
        return parsed == null || current == null ? null : current.getAdvancements().get(parsed);
    }

    @Override
    public boolean grantAdvancement(final ServerPlayer player, final String advancementId) {
        final AdvancementHolder holder = advancement(advancementId);
        if (holder == null) {
            return false;
        }
        final AdvancementProgress progress = player.getAdvancements().getOrStartProgress(holder);
        for (final String criterion : progress.getRemainingCriteria()) {
            player.getAdvancements().award(holder, criterion);
        }
        return true;
    }

    @Override
    public boolean revokeAdvancement(final ServerPlayer player, final String advancementId) {
        final AdvancementHolder holder = advancement(advancementId);
        if (holder == null) {
            return false;
        }
        final AdvancementProgress progress = player.getAdvancements().getOrStartProgress(holder);
        for (final String criterion : progress.getCompletedCriteria()) {
            player.getAdvancements().revoke(holder, criterion);
        }
        return true;
    }

    @Override
    public boolean hasAdvancement(final ServerPlayer player, final String advancementId) {
        final AdvancementHolder holder = advancement(advancementId);
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    @Override
    public void lightning(final ServerLevel level, final BlockPos pos, final boolean visualOnly) {
        final LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            bolt.setVisualOnly(visualOnly);
            level.addFreshEntity(bolt);
        }
    }

    @Override
    public void explode(final ServerLevel level, final double x, final double y, final double z, final float power,
                        final boolean fire, final boolean breakBlocks) {
        level.explode(null, x, y, z, power, fire,
                breakBlocks ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
    }

    @Override
    public void particles(final ServerLevel level, final ParticleOptions particle, final double x, final double y,
                          final double z, final int count, final double spreadX, final double spreadY,
                          final double spreadZ, final double speed) {
        level.sendParticles(particle, x, y, z, count, spreadX, spreadY, spreadZ, speed);
    }

    @Override
    public void sound(final ServerLevel level, final double x, final double y, final double z, final String soundId,
                      final float volume, final float pitch) {
        final Identifier id = Identifier.tryParse(soundId);
        if (id == null) {
            throw new IllegalArgumentException("Invalid sound id '" + soundId + "'");
        }
        final SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getOptional(id)
                .orElseGet(() -> SoundEvent.createVariableRangeEvent(id));
        level.playSound(null, x, y, z, sound, SoundSource.MASTER, volume, pitch);
    }

    @Override
    public boolean setBlock(final ServerLevel level, final BlockPos pos, final String blockId) {
        final Identifier id = ContentManager.get().resolveId(blockId);
        if (id == null) {
            return false;
        }
        final Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(id);
        if (block.isEmpty()) {
            return false;
        }
        final BlockState state = block.get().defaultBlockState();
        return level.setBlockAndUpdate(pos, state) || level.getBlockState(pos) == state;
    }

    @Override
    public void setVelocity(final Entity entity, final double x, final double y, final double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return;
        }
        entity.setDeltaMovement(x, y, z);
        markMoved(entity);
    }

    @Override
    public void push(final Entity entity, final double x, final double y, final double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            return;
        }
        entity.setDeltaMovement(entity.getDeltaMovement().add(x, y, z));
        markMoved(entity);
    }

    private static void markMoved(final Entity entity) {
        entity.needsSync = true;
        if (!entity.level().isClientSide()) {
            entity.syncVelocity = true;
        }
        if (entity.getDeltaMovement().y > 0) {
            entity.resetFallDistance();
        }
    }
}
