package com.afterburner.core;

import org.spongepowered.asm.mixin.Mixins;

final class MixinSetup {
	private MixinSetup() {
	}

	static void addConfig() {
		Mixins.addConfiguration("mixins.afterburner.json");
	}
}
