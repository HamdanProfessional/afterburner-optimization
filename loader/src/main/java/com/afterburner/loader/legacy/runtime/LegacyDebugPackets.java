package com.afterburner.loader.legacy.runtime;

@SuppressWarnings({"rawtypes", "unused"})
public final class LegacyDebugPackets {
    private LegacyDebugPackets() {
    }

    public static void sendGameTestAddMarker(final net.minecraft.server.level.ServerLevel a0, final net.minecraft.core.BlockPos a1, final java.lang.String a2, final int a3, final int a4) {
    }

    public static void sendGameTestClearPacket(final net.minecraft.server.level.ServerLevel a0) {
    }

    public static void sendPoiPacketsForChunk(final net.minecraft.server.level.ServerLevel a0, final net.minecraft.world.level.ChunkPos a1) {
    }

    public static void sendPoiAddedPacket(final net.minecraft.server.level.ServerLevel a0, final net.minecraft.core.BlockPos a1) {
    }

    public static void sendPoiRemovedPacket(final net.minecraft.server.level.ServerLevel a0, final net.minecraft.core.BlockPos a1) {
    }

    public static void sendPoiTicketCountPacket(final net.minecraft.server.level.ServerLevel a0, final net.minecraft.core.BlockPos a1) {
    }

    public static void sendPathFindingPacket(final net.minecraft.world.level.Level a0, final net.minecraft.world.entity.Mob a1, final net.minecraft.world.level.pathfinder.Path a2, final float a3) {
    }

    public static void sendNeighborsUpdatePacket(final net.minecraft.world.level.Level a0, final net.minecraft.core.BlockPos a1) {
    }

    public static void sendStructurePacket(final net.minecraft.world.level.WorldGenLevel a0, final net.minecraft.world.level.levelgen.structure.StructureStart a1) {
    }

    public static void sendGoalSelector(final net.minecraft.world.level.Level a0, final net.minecraft.world.entity.Mob a1, final net.minecraft.world.entity.ai.goal.GoalSelector a2) {
    }

    public static void sendRaids(final net.minecraft.server.level.ServerLevel a0, final java.util.Collection a1) {
    }

    public static void sendEntityBrain(final net.minecraft.world.entity.LivingEntity a0) {
    }

    public static void sendBeeInfo(final net.minecraft.world.entity.animal.bee.Bee a0) {
    }

    public static void sendBreezeInfo(final net.minecraft.world.entity.monster.breeze.Breeze a0) {
    }

    public static void sendGameEventInfo(final net.minecraft.world.level.Level a0, final net.minecraft.core.Holder a1, final net.minecraft.world.phys.Vec3 a2) {
    }

    public static void sendGameEventListenerInfo(final net.minecraft.world.level.Level a0, final net.minecraft.world.level.gameevent.GameEventListener a1) {
    }

    public static void sendHiveInfo(final net.minecraft.world.level.Level a0, final net.minecraft.core.BlockPos a1, final net.minecraft.world.level.block.state.BlockState a2, final net.minecraft.world.level.block.entity.BeehiveBlockEntity a3) {
    }
}
