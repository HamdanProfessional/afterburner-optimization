package com.afterburner.client.render;

public interface BuiltSection {
	int afterburner$meshVersion();

	void afterburner$meshChanged();

	int afterburner$builtAt();

	int afterburner$builtIndex();

	int afterburner$builtVersion();

	void afterburner$built(int build, int index, int version);

	int afterburner$frameAt();

	int afterburner$frameIndex();

	void afterburner$inFrame(int build, int index);

	int afterburner$listedAt();

	void afterburner$listed(int list);

	boolean afterburner$hasBlockEntities();
}
