package com.afterburner.labs.shaderpack.game;

import org.jspecify.annotations.Nullable;

public interface PackPass {
	enum Kind {
		SKY,
		WORLD,
		TRANSLUCENT,
		HAND,
		HAND_SOLID,
		HAND_WATER,
		SHADOW,
		SHADOW_DEPTH,
		OUTLINE;

		boolean shadow() {
			return this == SHADOW || this == SHADOW_DEPTH;
		}

		boolean hand() {
			return this == HAND || this == HAND_SOLID || this == HAND_WATER;
		}
	}

	PackPass.@Nullable Kind afterburner$packKind();

	void afterburner$setPackKind(PackPass.@Nullable Kind kind);
}
