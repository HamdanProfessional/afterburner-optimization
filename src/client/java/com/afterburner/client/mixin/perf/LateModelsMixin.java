package com.afterburner.client.mixin.perf;

import com.afterburner.client.load.LateModels;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelManager.class)
public abstract class LateModelsMixin {
	@Shadow
	private EntityModelSet entityModelSet;

	@WrapMethod(method = "reload")
	private CompletableFuture<Void> afterburner$late(PreparableReloadListener.SharedState currentReload, Executor taskExecutor,
			PreparableReloadListener.PreparationBarrier preparationBarrier, Executor reloadExecutor, Operation<CompletableFuture<Void>> original) {
		if (!LateModels.deferThisOne()) {
			LateModels.await("resource reload", false);
			return original.call(currentReload, taskExecutor, preparationBarrier, reloadExecutor);
		}
		LateModels.started(original.call(currentReload, taskExecutor, LateModels.NO_WAIT, reloadExecutor));
		return CompletableFuture.supplyAsync(EntityModelSet::vanilla, taskExecutor)
				.thenCompose(preparationBarrier::wait)
				.thenAcceptAsync(models -> this.entityModelSet = models, reloadExecutor);
	}

	@Inject(method = {"getBlockStateModelSet", "getBlockModelSet", "getFluidStateModelSet", "getItemModel", "getItemProperties", "requiresRender"}, at = @At("HEAD"))
	private void afterburner$waitForBake(CallbackInfoReturnable<?> cir) {
		if (!LateModels.settled()) LateModels.await("first use");
	}
}
