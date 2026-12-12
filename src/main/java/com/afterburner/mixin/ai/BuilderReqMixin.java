package com.afterburner.mixin.ai;

import com.afterburner.ai.MemoryReq;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

@Mixin(BehaviorBuilder.class)
public abstract class BuilderReqMixin implements MemoryReq.Holder {
	@Unique
	private static final ThreadLocal<MemoryReq> afterburner$pending = new ThreadLocal<>();

	@Unique
	private MemoryReq afterburner$req;

	@Override
	public MemoryReq afterburner$req() {
		return afterburner$req;
	}

	@Override
	public void afterburner$setReq(MemoryReq req) {
		afterburner$req = req;
	}

	@WrapOperation(
			method = "create(Ljava/util/function/Function;)Lnet/minecraft/world/entity/ai/behavior/OneShot;",
			at = @At(value = "INVOKE", target = "Ljava/util/function/Function;apply(Ljava/lang/Object;)Ljava/lang/Object;"))
	private static Object afterburner$readTree(Function<Object, Object> builder, Object instance, Operation<Object> original) {
		Object tree = original.call(builder, instance);
		afterburner$pending.set(tree instanceof MemoryReq.Holder h ? h.afterburner$req() : null);
		return tree;
	}

	@Inject(
			method = "create(Ljava/util/function/Function;)Lnet/minecraft/world/entity/ai/behavior/OneShot;",
			at = @At("RETURN"))
	private static void afterburner$giveToBehavior(Function<?, ?> builder, CallbackInfoReturnable<OneShot<?>> cir) {
		MemoryReq req = afterburner$pending.get();
		afterburner$pending.remove();
		if (req != null && cir.getReturnValue() instanceof MemoryReq.Holder h) h.afterburner$setReq(req);
	}
}
