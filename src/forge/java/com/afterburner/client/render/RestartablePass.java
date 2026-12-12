package com.afterburner.client.render;

import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

public interface RestartablePass {
	@Nullable RenderPassDescriptor afterburner$descriptor();

	void afterburner$setDescriptor(RenderPassDescriptor descriptor);

	boolean afterburner$restart(Runnable between);

	boolean afterburner$restart(Runnable between, @Nullable RenderPassDescriptor next);

	boolean afterburner$restartOnto(Runnable between, Supplier<@Nullable RenderPassDescriptor> next);
}
