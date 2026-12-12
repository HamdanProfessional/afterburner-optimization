package com.afterburner.entity;

import java.lang.reflect.Method;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.Team;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

public final class TeamFree {
	private static final String NAME = teamMethodName();
	private static final ClassValue<Boolean> PLAIN = new ClassValue<Boolean>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			if (NAME == null) return false;
			try {
				Class<?> declared = type.getMethod(NAME).getDeclaringClass();
				return declared == Entity.class || declared == EntityPlayer.class;
			} catch (NoSuchMethodException e) {
				return false;
			}
		}
	};

	private TeamFree() {
	}

	public static boolean of(Entity entity) {
		return PLAIN.get(entity.getClass());
	}

	private static String teamMethodName() {
		try {
			Method m = ObfuscationReflectionHelper.findMethod(Entity.class, "func_96124_cp", Team.class);
			return m.getName();
		} catch (RuntimeException e) {
			return null;
		}
	}
}
