package com.afterburner.loader.api.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public interface WorldControl {
    boolean isAvailable();

    void clearWeather(int durationTicks);

    void rain(int durationTicks);

    void thunder(int durationTicks);

    boolean isRaining();

    boolean isThundering();

    long time();

    long timeOfDay();

    void setTime(long ticks);

    void addTime(long ticks);

    float tickRate();

    void setTickRate(float ticksPerSecond);

    boolean isFrozen();

    void freeze(boolean frozen);

    void step(int ticks);

    void sprint(int ticks);

    boolean setGameRule(String rule, String value);

    int runCommand(String command);

    int runCommandAs(ServerPlayer player, String command);

    boolean grantAdvancement(ServerPlayer player, String advancementId);

    boolean revokeAdvancement(ServerPlayer player, String advancementId);

    boolean hasAdvancement(ServerPlayer player, String advancementId);

    void lightning(ServerLevel level, BlockPos pos, boolean visualOnly);

    void explode(ServerLevel level, double x, double y, double z, float power, boolean fire, boolean breakBlocks);

    void particles(ServerLevel level, ParticleOptions particle, double x, double y, double z, int count,
                   double spreadX, double spreadY, double spreadZ, double speed);

    void sound(ServerLevel level, double x, double y, double z, String soundId, float volume, float pitch);

    boolean setBlock(ServerLevel level, BlockPos pos, String blockId);

    void setVelocity(Entity entity, double x, double y, double z);

    void push(Entity entity, double x, double y, double z);
}
