package com.afterburner.loader.legacy.runtime;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingFallEvent;

public final class LegacyLoaderHooks3 {
    private LegacyLoaderHooks3() {
    }

    static boolean entityInvulnerableTo(final Entity self, final DamageSource source, final boolean base) {
        return base;
    }

    public static float fallDistance(final LivingFallEvent self) {
        return (float) self.getDistance();
    }

    public static void setFallDistance(final LivingFallEvent self, final float distance) {
        self.setDistance(distance);
    }

    public static boolean canEntityGrief(final Level level, final Entity entity) {
        return level instanceof ServerLevel server && ForgeEventFactory.getMobGriefingEvent(server, entity);
    }
}
