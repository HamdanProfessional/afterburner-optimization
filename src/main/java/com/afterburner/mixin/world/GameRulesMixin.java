package com.afterburner.mixin.world;

import java.util.HashMap;
import java.util.TreeMap;
import net.minecraft.world.GameRules;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRules.class)
public abstract class GameRulesMixin {
	@Shadow
	@Final
	private TreeMap<String, Object> rules;
	@Unique
	private final HashMap<String, Object> ab$byName = new HashMap<>();

	@Inject(method = "addGameRule", at = @At("TAIL"))
	private void ab$mirror(String key, String value, GameRules.ValueType type, CallbackInfo ci) {
		ab$byName.put(key, rules.get(key));
	}

	@Redirect(method = {"getString", "getBoolean", "getInt"},
			at = @At(value = "INVOKE", target = "Ljava/util/TreeMap;get(Ljava/lang/Object;)Ljava/lang/Object;"))
	private Object ab$get(TreeMap<String, Object> map, Object name) {
		return name != null ? ab$byName.get(name) : map.get(name);
	}
}
