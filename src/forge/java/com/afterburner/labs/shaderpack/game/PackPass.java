package com.afterburner.labs.shaderpack.game;

public final class PackPass {
	public enum Kind {
		SKY,
		WORLD,
		TRANSLUCENT,
		HAND,
		HAND_WATER,
		SHADOW,
		SHADOW_DEPTH;

		boolean shadow() {
			return this == SHADOW || this == SHADOW_DEPTH;
		}

		boolean hand() {
			return this == HAND || this == HAND_WATER;
		}
	}

	private PackPass() {
	}
}
