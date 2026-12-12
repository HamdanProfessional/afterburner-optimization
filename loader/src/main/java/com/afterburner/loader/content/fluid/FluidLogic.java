package com.afterburner.loader.content.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.living.LivingFallEvent;

public final class FluidLogic {
    private FluidLogic() {}

    public static void registerEvents() {
        LivingFallEvent.BUS.addListener(FluidLogic::onFall);
    }

    private static void onFall(final LivingFallEvent event) {
        final float modifier = modifier(event.getEntity());
        if (modifier < 1.0F) {
            event.setDistance(event.getDistance() * modifier);
        }
    }

    static float modifier(final Entity entity) {
        final Level level = entity.level();
        final AABB box = entity.getBoundingBox().deflate(1.0E-5);
        float modifier = 1.0F;
        for (final BlockPos pos : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            final FluidState fluid = level.getFluidState(pos);
            if (fluid.isEmpty() || !(fluid.getFluidType() instanceof SlotFluidType type) || !type.slot().isBound()
                    || pos.getY() + fluid.getHeight(level, pos) <= box.minY) {
                continue;
            }
            modifier = Math.min(modifier, entity.getFluidFallDistanceModifier(type));
        }
        return modifier;
    }
}
