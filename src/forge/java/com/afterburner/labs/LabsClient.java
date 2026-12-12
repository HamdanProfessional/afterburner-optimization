package com.afterburner.labs;

import com.afterburner.labs.lod.Lod;

public final class LabsClient {
	private LabsClient() {
	}

	public static void init() {
		Lod.init();
	}
}
