package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.RuleIndex;
import java.util.Arrays;
import java.util.Map;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GameRules.class)
public abstract class GameRuleLookupMixin {
	@Unique
	private volatile GameRules.Value<?>[] afterburner$values = new GameRules.Value<?>[0];

	@Redirect(method = "getRule", at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
	private Object afterburner$quickRule(Map<?, ?> rules, Object key) {
		if (MixinFailures.failed(Features.FAST_GAME_RULES) || !(key instanceof RuleIndex indexed)) return rules.get(key);
		int index = indexed.afterburner$ruleIndex();
		GameRules.Value<?>[] values = afterburner$values;
		if (index < values.length) {
			GameRules.Value<?> value = values[index];
			if (value != null) {
				if (RuleIndex.Check.ON) RuleIndex.Check.compared(value, rules.get(key));
				return value;
			}
		}
		Object value = rules.get(key);
		if (value instanceof GameRules.Value<?> rule) {
			GameRules.Value<?>[] grown = Arrays.copyOf(values, Math.max(values.length, index + 1));
			grown[index] = rule;
			afterburner$values = grown;
		}
		return value;
	}
}
