package com.afterburner.client.render;

import com.mojang.blaze3d.systems.RenderPassDescriptor;
import org.jspecify.annotations.Nullable;

public interface RestartablePass {
	@Nullable RenderPassDescriptor afterburner$descriptor();

	void afterburner$setDescriptor(RenderPassDescriptor descriptor);

	boolean afterburner$restart(Runnable between);

	boolean afterburner$restart(Runnable between, @Nullable RenderPassDescriptor next);
}
