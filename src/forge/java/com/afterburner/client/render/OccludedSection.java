package com.afterburner.client.render;

public interface OccludedSection {
	long afterburner$hiddenAt();

	float afterburner$allowed();

	void afterburner$setHiddenAt(long frame, float allowed);
}
