package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public abstract class LegacyFlyingMob extends Mob {
    protected LegacyFlyingMob(final EntityType<? extends LegacyFlyingMob> type, final Level level) {
        super(type, level);
    }

    @Override
    protected void checkFallDamage(final double y, final boolean onGround, final BlockState state, final BlockPos pos) {
    }

    @Override
    public boolean onClimbable() {
        return false;
    }

    @Override
    public void travel(final Vec3 input) {
        if (isLocalInstanceAuthoritative()) {
            if (isInWater()) {
                moveRelative(0.02F, input);
                move(MoverType.SELF, getDeltaMovement());
                setDeltaMovement(getDeltaMovement().scale(0.8));
            } else if (isInLava()) {
                moveRelative(0.02F, input);
                move(MoverType.SELF, getDeltaMovement());
                setDeltaMovement(getDeltaMovement().scale(0.5));
            } else {
                float friction = 0.91F;
                if (onGround()) {
                    friction = level().getBlockState(getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction() * 0.91F;
                }
                final float acceleration = 0.16277136F / (friction * friction * friction);
                friction = 0.91F;
                if (onGround()) {
                    friction = level().getBlockState(getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction() * 0.91F;
                }
                moveRelative(onGround() ? 0.1F * acceleration : 0.02F, input);
                move(MoverType.SELF, getDeltaMovement());
                setDeltaMovement(getDeltaMovement().scale(friction));
            }
        }
        calculateEntityAnimation(true);
    }
}
