package com.afterburner.client.render;

public interface BatchedSection {
	ChunkBatcher.SectionMesh[] afterburner$meshes();

	void afterburner$meshChanged(int layer);

	int afterburner$meshVersion(int layer);

	int afterburner$builtVersion(int layer);

	void afterburner$built(int layer, int version);

	int afterburner$frameAt(int layer);

	int afterburner$frameIndex(int layer);

	void afterburner$inFrame(int layer, int stamp, int index);

	int afterburner$listStamp();

	void afterburner$listStamp(int stamp);

	boolean afterburner$isEmpty(int layer);
}
