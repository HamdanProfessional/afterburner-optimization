package com.afterburner.tick;

public interface ParkedTicks {
	void afterburner$attach();

	void afterburner$wake(long chunk);

	int afterburner$parked();
}
