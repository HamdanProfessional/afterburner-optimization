package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.players.CachedUserNameToIdResolver;
import net.minecraft.server.players.UserNameToIdResolver;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClocks;

import com.afterburner.loader.legacy.runtime.LegacyCallbackHooks.LegacyCallback;

public final class LegacyCallbackHooks2 {
    private LegacyCallbackHooks2() {
    }

    public static ProfilerFiller getProfiler(final Level self) {
        return Profiler.get();
    }

    public static Supplier<ProfilerFiller> getProfilerSupplier(final Level self) {
        return Profiler::get;
    }

    public static boolean isDay(final Level self) {
        return !self.dimensionType().hasFixedTime() && self.getSkyDarken() < 4;
    }

    public static boolean isNight(final Level self) {
        return !self.dimensionType().hasFixedTime() && !isDay(self);
    }

    public static float getTimeOfDay(final Level self, final float partialTick) {
        return (float) Mth.frac((double) self.getDefaultClockTime() / 24000.0 - 0.25);
    }

    public static void neighborChanged(final Level self, final BlockPos pos, final Block block, final BlockPos fromPos) {
        self.neighborChanged(pos, block, LegacyCallbackHooks.orientation(pos, fromPos));
    }

    public static BlockPos getSharedSpawnPos(final Level self) {
        return self.getRespawnData().pos();
    }

    public static float getSharedSpawnAngle(final Level self) {
        return self.getRespawnData().yaw();
    }

    public static void setDayTime(final ServerLevel self, final long time) {
        final ServerClockManager clocks = self.clockManager();
        self.registryAccess().get(WorldClocks.OVERWORLD).ifPresent(clock -> clocks.setTotalTicks(clock, time));
    }

    public static void setWeatherParameters(final ServerLevel self, final int clearWeatherTime, final int rainTime,
            final boolean raining, final boolean thundering) {
        final WeatherData data = self.getWeatherData();
        data.setClearWeatherTime(clearWeatherTime);
        data.setRainTime(rainTime);
        data.setThunderTime(rainTime);
        data.setRaining(raining);
        data.setThundering(thundering);
    }

    public static CachedUserNameToIdResolver getProfileCache(final MinecraftServer self) {
        final UserNameToIdResolver resolver = self.services().nameToIdCache();
        return resolver instanceof CachedUserNameToIdResolver cache ? cache : null;
    }

    public static void addRegionTicket(final ServerChunkCache self, final TicketType type, final ChunkPos pos,
            final int radius, final Object value) {
        self.addTicketWithRadius(type, pos, radius);
    }

    public static void removeRegionTicket(final ServerChunkCache self, final TicketType type, final ChunkPos pos,
            final int radius, final Object value) {
        self.removeTicketWithRadius(type, pos, radius);
    }

    public static List<?> startsForStructure(final StructureManager self, final ChunkPos pos,
            final java.util.function.Predicate<Structure> predicate) {
        return self.startsForStructure(pos.x(), pos.z(), predicate);
    }

    public static SignText getFrontText(final SignBlockEntity self) {
        return self.getText(SignTextSlot.FRONT);
    }

    public static SignText getBackText(final SignBlockEntity self) {
        return self.getText(SignTextSlot.BACK);
    }

    public static SignText getText(final SignBlockEntity self, final boolean front) {
        return self.getText(front ? SignTextSlot.FRONT : SignTextSlot.BACK);
    }

    public static boolean setText(final SignBlockEntity self, final SignText text, final boolean front) {
        self.setText(text, front ? SignTextSlot.FRONT : SignTextSlot.BACK);
        return true;
    }

    public static boolean updateText(final SignBlockEntity self,
            final java.util.function.UnaryOperator<SignText> operator, final boolean front) {
        return self.updateText(operator, front ? SignTextSlot.FRONT : SignTextSlot.BACK);
    }

    public static SignText setMessage(final SignText self, final int line, final Component message) {
        return self.asMutable().setLine(line, message).asImmutable();
    }

    public static SignText setHasGlowingText(final SignText self, final boolean glowing) {
        return self.withGlowingText(glowing);
    }

    public static Component[] getMessages(final SignText self, final boolean filtered) {
        final List<Component> messages = self.getMessages(filtered);
        return messages.toArray(new Component[0]);
    }

    private static Object call(final LegacyCallback callback) {
        return LegacyCallbackHooks.call(callback);
    }
}
