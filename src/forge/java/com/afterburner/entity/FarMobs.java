package com.afterburner.entity;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;

public final class FarMobs {
	private static final int START = Math.max(0, Integer.getInteger("afterburner.farMobAiDistance", 48));
	private static final int MAX = Math.clamp(Integer.getInteger("afterburner.farMobAiMaxInterval", 10), 1, 100);
	private static final int STEP = 16;
	private static final int RECHECK = 20;

	public interface Throttled {
		int afterburner$interval();

		void afterburner$setInterval(int interval);
	}

	private FarMobs() {
	}

	public static boolean skip(Mob mob) {
		Throttled throttled = (Throttled) mob;
		int phase = mob.tickCount + mob.getId();
		if (throttled.afterburner$interval() == 0 || phase % RECHECK == 0) throttled.afterburner$setInterval(interval(mob));
		int interval = throttled.afterburner$interval();
		return interval > 1 && phase % interval != 0;
	}

	private static int interval(Mob mob) {
		if (mob.getTarget() != null || mob.isPassenger() || mob.isVehicle() || mob.isLeashed() || mob instanceof EnderDragon || mob instanceof WitherBoss) {
			return 1;
		}
		int start = (int) DimensionSettings.get(mob.level(), "farMobAiDistance", START, 0, 1024);
		int max = (int) DimensionSettings.get(mob.level(), "farMobAiMaxInterval", MAX, 1, 100);
		Player player = mob.level().getNearestPlayer(mob, -1.0);
		if (player == null) return max;
		double distance = Math.sqrt(player.distanceToSqr(mob));
		if (distance <= start) return 1;
		return Math.min(max, 1 + (int) ((distance - start) / STEP));
	}
}
