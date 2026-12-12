package com.afterburner.mixin.ai;

import com.afterburner.ai.MemoryReq;
import com.mojang.datafixers.kinds.App;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(targets = "net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder$Instance")
public abstract class BuilderInstanceMixin {
	private static final String BUILDER = "Lnet/minecraft/world/entity/ai/behavior/declarative/BehaviorBuilder;";
	private static final String APP = "Lcom/mojang/datafixers/kinds/App;";

	@Inject(method = "map(Ljava/util/function/Function;" + APP + ")" + BUILDER, at = @At("RETURN"))
	private void afterburner$map(java.util.function.Function<?, ?> func, App<?, ?> ts, CallbackInfoReturnable<BehaviorBuilder<?, ?>> cir) {
		afterburner$combine(cir.getReturnValue(), ts);
	}

	@Inject(method = "ap2(" + APP + APP + APP + ")" + BUILDER, at = @At("RETURN"))
	private void afterburner$ap2(App<?, ?> func, App<?, ?> a, App<?, ?> b, CallbackInfoReturnable<BehaviorBuilder<?, ?>> cir) {
		afterburner$combine(cir.getReturnValue(), a, b);
	}

	@Inject(method = "ap3(" + APP + APP + APP + APP + ")" + BUILDER, at = @At("RETURN"))
	private void afterburner$ap3(App<?, ?> func, App<?, ?> a, App<?, ?> b, App<?, ?> c, CallbackInfoReturnable<BehaviorBuilder<?, ?>> cir) {
		afterburner$combine(cir.getReturnValue(), a, b, c);
	}

	@Inject(method = "ap4(" + APP + APP + APP + APP + APP + ")" + BUILDER, at = @At("RETURN"))
	private void afterburner$ap4(App<?, ?> func, App<?, ?> a, App<?, ?> b, App<?, ?> c, App<?, ?> d, CallbackInfoReturnable<BehaviorBuilder<?, ?>> cir) {
		afterburner$combine(cir.getReturnValue(), a, b, c, d);
	}

	@Unique
	private static void afterburner$combine(Object result, App<?, ?>... parts) {
		if (!(result instanceof MemoryReq.Holder holder)) return;
		List<MemoryModuleType<?>> types = new ArrayList<>();
		List<MemoryStatus> statuses = new ArrayList<>();
		for (App<?, ?> part : parts) {
			if (!(part instanceof MemoryReq.Holder h) || h.afterburner$req() == null) break;
			MemoryReq req = h.afterburner$req();
			for (int i = 0; i < req.types().length; i++) {
				types.add(req.types()[i]);
				statuses.add(req.statuses()[i]);
			}
			if (req.closed()) break;
		}
		holder.afterburner$setReq(new MemoryReq(types.toArray(new MemoryModuleType<?>[0]), statuses.toArray(new MemoryStatus[0]), true));
	}
}
