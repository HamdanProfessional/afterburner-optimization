package com.afterburner;

import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinErrorHandler;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class AfterburnerErrorHandler implements IMixinErrorHandler {
	@Override
	public ErrorAction onPrepareError(IMixinConfig config, Throwable th, IMixinInfo mixin, ErrorAction action) {
		return handle("(preparing)", th, mixin, action);
	}

	@Override
	public ErrorAction onApplyError(String targetClassName, Throwable th, IMixinInfo mixin, ErrorAction action) {
		return handle(targetClassName, th, mixin, action);
	}

	private static ErrorAction handle(String target, Throwable th, IMixinInfo mixin, ErrorAction action) {
		String className = mixin.getClassName();
		if (MixinFailures.STRICT || !className.startsWith("com.afterburner.")) return action;
		String name = className.substring(className.lastIndexOf('.') + 1);
		Set<Features> affected = new LinkedHashSet<>();
		Features own = AfterburnerMixinPlugin.featureOf(name);
		if (own != null) affected.add(own);
		List<String> targets = target.startsWith("(") ? mixin.getTargetClasses() : List.of(target);
		for (String t : targets) {
			for (String other : MixinIndex.mixinsOn(t)) {
				Features f = AfterburnerMixinPlugin.featureOf(other);
				if (f != null) affected.add(f);
			}
		}
		for (Features f : affected) {
			if (MixinFailures.isHard(f)) {
				MixinFailures.explainHard(f, name, target, th);
				return action;
			}
		}
		MixinFailures.record(affected, name, target, th);
		return ErrorAction.WARN;
	}
}
