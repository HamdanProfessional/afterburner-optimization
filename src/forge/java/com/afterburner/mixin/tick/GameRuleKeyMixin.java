package com.afterburner.mixin.tick;

import com.afterburner.tick.RuleIndex;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(GameRules.Key.class)
public abstract class GameRuleKeyMixin implements RuleIndex {
	@Unique
	private volatile int afterburner$index = -1;

	@Override
	public int afterburner$ruleIndex() {
		int index = afterburner$index;
		if (index == -1) {
			synchronized (this) {
				index = afterburner$index;
				if (index == -1) afterburner$index = index = NEXT.getAndIncrement();
			}
		}
		return index;
	}
}
