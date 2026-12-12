package com.afterburner.client.render;

public interface OccludedObject {
	long afterburner$hiddenAt();

	double afterburner$movedSq(double x, double y, double z);

	void afterburner$setHiddenAt(long frame, double x, double y, double z);
}
