package com.afterburner.mixin.client;

import java.util.concurrent.ThreadFactory;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChunkRenderDispatcher.class)
public abstract class WorkerPriorityMixin {
	@Redirect(method = "<init>(I)V", at = @At(value = "INVOKE",
			target = "Ljava/util/concurrent/ThreadFactory;newThread(Ljava/lang/Runnable;)Ljava/lang/Thread;"))
	private Thread ab$lower(ThreadFactory factory, Runnable worker) {
		Thread thread = factory.newThread(worker);
		thread.setPriority(Thread.NORM_PRIORITY - 1);
		return thread;
	}
}
