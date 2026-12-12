package com.afterburner.client.render;

public interface SeenSprite {
	int afterburner$seenAt();

	void afterburner$see(int tick);

	int afterburner$listed();

	void afterburner$list(int stamp);
}
