package com.afterburner;

import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.ModContainer;

public final class EarlyStart implements LanguageAdapter {
	public EarlyStart() {
		JitDirectives.install("loader");
	}

	@Override
	public <T> T create(ModContainer mod, String value, Class<T> type) {
		throw new UnsupportedOperationException("Afterburner's early start makes no entrypoints");
	}
}
