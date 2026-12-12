package com.afterburner.client.render;

public interface OccludedObject {
	long afterburner$hiddenAt();

	float afterburner$allowed();

	double afterburner$movedSq(double x, double y, double z);

	void afterburner$setHiddenAt(long frame, float allowed, double x, double y, double z);
}
