package com.afterburner.labs.shaderpack.game;

public final class PackPass {
	public enum Kind {
		SKY,
		WORLD,
		TRANSLUCENT,
		HAND,
		SHADOW,
		SHADOW_DEPTH;

		boolean shadow() {
			return this == SHADOW || this == SHADOW_DEPTH;
		}
	}

	private PackPass() {
	}
}
