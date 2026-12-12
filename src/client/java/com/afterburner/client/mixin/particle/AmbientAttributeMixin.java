package com.afterburner.client.mixin.particle;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientLevel.class)
public class AmbientAttributeMixin {
	@Unique
	private static final int SLOTS = 2048;
	@Unique
	private static final int LIFE = 5;

	@Unique
	private final long[] afterburner$cells = new long[SLOTS];
	@Unique
	private final long[] afterburner$times = new long[SLOTS];
	@Unique
	private final Object[] afterburner$answers = new Object[SLOTS];

	@Redirect(method = "doAnimateTick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem;getValue(Lnet/minecraft/world/attribute/EnvironmentAttribute;Lnet/minecraft/core/BlockPos;)Ljava/lang/Object;"))
	private <Value> Value afterburner$ambient(EnvironmentAttributeSystem system, EnvironmentAttribute<Value> attribute, BlockPos pos) {
		if (MixinFailures.failed(Features.FAST_PARTICLES)) return system.getValue(attribute, pos);
		long cell = BlockPos.asLong(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2);
		int slot = (int) (cell * 0x9E3779B97F4A7C15L >>> 53);
		long time = (((ClientLevel) (Object) this).getGameTime() >> LIFE) + 1;
		if (afterburner$cells[slot] == cell && afterburner$times[slot] == time) {
			@SuppressWarnings("unchecked")
			Value known = (Value) afterburner$answers[slot];
			return known;
		}
		Value value = system.getValue(attribute, pos);
		afterburner$cells[slot] = cell;
		afterburner$times[slot] = time;
		afterburner$answers[slot] = value;
		return value;
	}
}
