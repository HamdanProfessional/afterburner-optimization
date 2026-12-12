package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.event.level.BlockEvent;

public final class LegacyForgeTailHooks {
    private static final int MOD_SHIFT = 1;
    private static final int MOD_CONTROL = 2;
    private static final int MOD_ALT = 4;
    private static final int MOD_SUPER = 8;
    private static final int KEY_LEFT_SUPER = 343;
    private static final int KEY_RIGHT_SUPER = 347;

    private LegacyForgeTailHooks() {
    }

    private static Result result(final LegacyEventResult result) {
        return result == null ? Result.DEFAULT : Result.valueOf(result.name());
    }

    private static LegacyEventResult legacy(final Result result) {
        return result == null ? LegacyEventResult.DEFAULT : LegacyEventResult.valueOf(result.name());
    }

    public static void setUseBlock(final PlayerInteractEvent.RightClickBlock event, final LegacyEventResult use) {
        event.setUseBlock(result(use));
    }

    public static void setUseItem(final PlayerInteractEvent.RightClickBlock event, final LegacyEventResult use) {
        event.setUseItem(result(use));
    }

    public static LegacyEventResult getUseBlock(final PlayerInteractEvent.RightClickBlock event) {
        return legacy(event.getUseBlock());
    }

    public static LegacyEventResult getUseItem(final PlayerInteractEvent.RightClickBlock event) {
        return legacy(event.getUseItem());
    }

    public static BlockEvent.BreakEvent breakEvent(final Level level, final BlockPos pos, final BlockState state, final Player player) {
        return new BlockEvent.BreakEvent(level, pos, state, player, Result.DEFAULT);
    }

    public static BlockPos newSpawn(final PlayerSetSpawnEvent event) {
        final ServerPlayer.RespawnConfig config = event.getConfig();
        return config == null ? null : config.respawnData().pos();
    }

    public static boolean isAttack(final InputEvent.InteractionKeyMappingTriggered event) {
        return event.getKeyMapping() == Minecraft.getInstance().options.keyAttack;
    }

    public static boolean isUseItem(final InputEvent.InteractionKeyMappingTriggered event) {
        return event.getKeyMapping() == Minecraft.getInstance().options.keyUse;
    }

    public static boolean isPickBlock(final InputEvent.InteractionKeyMappingTriggered event) {
        return event.getKeyMapping() == Minecraft.getInstance().options.keyPickItem;
    }

    public static int characterModifiers(final ScreenEvent.CharacterTyped event) {
        final Minecraft minecraft = Minecraft.getInstance();
        int modifiers = 0;
        if (minecraft.hasShiftDown()) {
            modifiers |= MOD_SHIFT;
        }
        if (minecraft.hasControlDown()) {
            modifiers |= MOD_CONTROL;
        }
        if (minecraft.hasAltDown()) {
            modifiers |= MOD_ALT;
        }
        if (com.mojang.blaze3d.platform.InputConstants.isKeyDown(KEY_LEFT_SUPER)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(KEY_RIGHT_SUPER)) {
            modifiers |= MOD_SUPER;
        }
        return modifiers;
    }

    public static net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn finalizeSpawn(final net.minecraft.world.entity.Mob mob,
            final net.minecraft.world.level.ServerLevelAccessor level, final double x, final double y, final double z,
            final net.minecraft.world.DifficultyInstance difficulty, final net.minecraft.world.entity.EntitySpawnReason reason,
            final net.minecraft.world.entity.SpawnGroupData groupData, final net.minecraft.nbt.CompoundTag tag,
            final net.minecraft.world.level.BaseSpawner spawner) {
        final net.minecraft.world.level.storage.ValueInput input = tag == null ? null
                : net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), tag);
        return new net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn(mob, level, x, y, z, difficulty, reason, groupData, input, spawner);
    }
}
