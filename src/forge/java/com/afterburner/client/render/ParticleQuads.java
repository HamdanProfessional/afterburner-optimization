package com.afterburner.client.render;

import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class ParticleQuads {
	private ParticleQuads() {
	}

	public static Vector3f corner(Quaternionf rotation, Vector3f scratch, float x, float y, float z, float nx, float ny, float scale) {
		return scratch.set(nx, ny, 0.0F).rotate(rotation).mul(scale).add(x, y, z);
	}

	public static Quaternionf rotation(Quaternionf scratch, float xRot, float yRot, float zRot, float wRot) {
		return scratch.set(xRot, yRot, zRot, wRot);
	}
}
