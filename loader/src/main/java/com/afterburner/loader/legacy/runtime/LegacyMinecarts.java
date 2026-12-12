package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.entity.vehicle.minecart.MinecartCommandBlock;
import net.minecraft.world.entity.vehicle.minecart.MinecartFurnace;
import net.minecraft.world.entity.vehicle.minecart.MinecartHopper;
import net.minecraft.world.entity.vehicle.minecart.MinecartSpawner;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class LegacyMinecarts {
    private LegacyMinecarts() {
    }

    public enum Type {
        RIDEABLE, CHEST, FURNACE, TNT, SPAWNER, HOPPER, COMMAND_BLOCK;

        public EntityType<? extends AbstractMinecart> entityType() {
            return switch (this) {
                case CHEST -> EntityTypes.CHEST_MINECART;
                case FURNACE -> EntityTypes.FURNACE_MINECART;
                case TNT -> EntityTypes.TNT_MINECART;
                case SPAWNER -> EntityTypes.SPAWNER_MINECART;
                case HOPPER -> EntityTypes.HOPPER_MINECART;
                case COMMAND_BLOCK -> EntityTypes.COMMAND_BLOCK_MINECART;
                default -> EntityTypes.MINECART;
            };
        }
    }

    public static Type type(final AbstractMinecart cart) {
        if (cart instanceof MinecartChest) {
            return Type.CHEST;
        }
        if (cart instanceof MinecartFurnace) {
            return Type.FURNACE;
        }
        if (cart instanceof MinecartTNT) {
            return Type.TNT;
        }
        if (cart instanceof MinecartSpawner) {
            return Type.SPAWNER;
        }
        if (cart instanceof MinecartHopper) {
            return Type.HOPPER;
        }
        if (cart instanceof MinecartCommandBlock) {
            return Type.COMMAND_BLOCK;
        }
        return Type.RIDEABLE;
    }

    public static AbstractMinecart create(final ServerLevel level, final double x, final double y, final double z,
            final Type type, final ItemStack stack, final Player player) {
        return AbstractMinecart.createMinecart(level, x, y, z, type.entityType(),
                player != null ? EntitySpawnReason.SPAWN_ITEM_USE : EntitySpawnReason.DISPENSER, stack, player);
    }

    public static double maxSpeedWithRail(final AbstractMinecart cart) {
        if (cart.level() instanceof final ServerLevel level) {
            return cart.getBehavior().getMaxSpeed(level);
        }
        return (cart.isInWater() ? 4.0 : 8.0) / 20.0;
    }

    public static void moveOnRail(final AbstractMinecart cart, final BlockPos pos) {
        final double slow = cart.isVehicle() ? 0.75 : 1.0;
        final double max = maxSpeedWithRail(cart);
        final Vec3 motion = cart.getDeltaMovement();
        cart.move(MoverType.SELF, new Vec3(Mth.clamp(slow * motion.x, -max, max), 0.0,
                Mth.clamp(slow * motion.z, -max, max)));
    }

    public static float maxCartSpeedOnRail(final AbstractMinecart cart) {
        return 1.2F;
    }

    public static float railMaxSpeed(final BaseRailBlock rail, final BlockState state, final Level level,
            final BlockPos pos, final AbstractMinecart cart) {
        if (cart instanceof MinecartFurnace) {
            return cart.isInWater() ? 0.15F : 0.2F;
        }
        return cart.isInWater() ? 0.2F : 0.4F;
    }

    public static boolean canUseRail(final AbstractMinecart cart) {
        return true;
    }

    public static double slopeAdjustment(final AbstractMinecart cart) {
        return 0.0078125;
    }

    public static Vec3 pos(final AbstractMinecart cart, final double x, final double y, final double z) {
        return oldBehavior(cart).getPos(x, y, z);
    }

    public static Vec3 posOffs(final AbstractMinecart cart, final double x, final double y, final double z,
            final double offset) {
        return oldBehavior(cart).getPosOffs(x, y, z, offset);
    }

    private static OldMinecartBehavior oldBehavior(final AbstractMinecart cart) {
        return cart.getBehavior() instanceof final OldMinecartBehavior old ? old : new OldMinecartBehavior(cart);
    }
}
