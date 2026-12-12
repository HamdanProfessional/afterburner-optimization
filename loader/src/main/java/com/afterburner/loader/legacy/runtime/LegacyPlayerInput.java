package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.phys.Vec2;

public class LegacyPlayerInput {
    public float leftImpulse;
    public float forwardImpulse;
    public boolean up;
    public boolean down;
    public boolean left;
    public boolean right;
    public boolean jumping;
    public boolean shiftKeyDown;

    public LegacyPlayerInput() {
    }

    public void tick(final boolean isMoving, final float amount) {
    }

    public Vec2 getMoveVector() {
        return new Vec2(leftImpulse, forwardImpulse);
    }

    public boolean hasForwardImpulse() {
        return forwardImpulse > 1.0E-5F;
    }
}
