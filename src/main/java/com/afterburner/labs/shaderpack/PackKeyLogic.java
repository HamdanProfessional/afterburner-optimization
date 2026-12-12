package com.afterburner.labs.shaderpack;

import java.util.List;

public final class PackKeyLogic {
	public interface Host {
		String selected();

		void select(String pack);

		void reload();

		List<String> available();

		void say(String key, Object... args);

		void openScreen();

		List<PackErrors.Error> errors();

		String openKeyName();
	}

	private final Host host;
	private String last = "";
	private List<PackErrors.Error> told = List.of();

	public PackKeyLogic(Host host) {
		this.host = host;
	}

	public void toggle() {
		String now = this.host.selected();
		if (!now.isEmpty()) {
			this.last = now;
			this.host.select("");
			this.host.say("afterburner.shaders.key.off");
			return;
		}
		List<String> packs = this.host.available();
		String pick = packs.contains(this.last) ? this.last : packs.isEmpty() ? "" : packs.getFirst();
		if (pick.isEmpty()) {
			this.host.say("afterburner.shaders.key.nopacks");
			return;
		}
		this.told = List.of();
		this.host.select(pick);
		this.host.say("afterburner.shaders.key.on", pick);
	}

	public void reload() {
		String now = this.host.selected();
		if (now.isEmpty()) {
			this.host.say("afterburner.shaders.key.none");
			return;
		}
		this.told = List.of();
		this.host.reload();
		this.host.say("afterburner.shaders.key.reload", now);
	}

	public void open() {
		this.host.openScreen();
	}

	public void checkErrors() {
		List<PackErrors.Error> now = this.host.errors();
		if (now.isEmpty()) {
			this.told = List.of();
			return;
		}
		if (now.equals(this.told)) return;
		this.told = now;
		this.host.say("afterburner.shaders.errors.chat", now.size(), this.host.openKeyName());
	}
}
