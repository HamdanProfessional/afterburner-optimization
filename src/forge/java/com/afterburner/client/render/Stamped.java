package com.afterburner.client.render;

import org.jspecify.annotations.Nullable;

public interface Stamped {
	@Nullable
	BuildStamp afterburner$stamp();

	void afterburner$setStamp(BuildStamp stamp);
}
