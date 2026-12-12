package com.afterburner.client.load;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LateModels {
	private static final Logger LOG = LoggerFactory.getLogger("afterburner");
	public static final PreparableReloadListener.PreparationBarrier NO_WAIT = new PreparableReloadListener.PreparationBarrier() {
		@Override
		public <T> CompletableFuture<T> wait(T t) {
			return CompletableFuture.completedFuture(t);
		}
	};

	private static volatile @Nullable CompletableFuture<Void> pending;
	private static boolean seenFirst;
	private static volatile long startNanos;

	private LateModels() {
	}

	public static synchronized boolean deferThisOne() {
		if (seenFirst) return false;
		seenFirst = true;
		return Features.LATE_MODELS.enabled() && !MixinFailures.failed(Features.LATE_MODELS);
	}

	public static void started(CompletableFuture<Void> bake) {
		startNanos = System.nanoTime();
		pending = bake;
		bake.whenComplete((ignored, error) -> {
			if (error != null) LOG.error("[Afterburner] Block models baked after the loading screen failed", error);
			else LOG.info("[Afterburner] Block and item models baked behind the title screen ({} ms after the load started them)", (System.nanoTime() - startNanos) / 1_000_000);
		});
	}

	public static boolean settled() {
		return pending == null;
	}

	public static void await(String why) {
		await(why, true);
	}

	public static void await(String why, boolean rethrow) {
		CompletableFuture<Void> bake = pending;
		if (bake == null) return;
		if (!bake.isDone()) {
			long t0 = System.nanoTime();
			Minecraft minecraft = Minecraft.getInstance();
			if (minecraft != null && minecraft.isSameThread()) minecraft.managedBlock(bake::isDone);
			else bake.exceptionally(error -> null).join();
			LOG.info("[Afterburner] Waited {} ms for the block models ({})", (System.nanoTime() - t0) / 1_000_000, why);
		}
		pending = null;
		if (rethrow && bake.isCompletedExceptionally()) {
			try {
				bake.join();
			} catch (CompletionException e) {
				throw new IllegalStateException("Block models baked after the loading screen failed", e.getCause());
			}
		}
	}
}
