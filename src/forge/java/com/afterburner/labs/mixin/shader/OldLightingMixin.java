package com.afterburner.labs.mixin.shader;

import com.afterburner.client.render.TerrainExtras;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.CardinalLighting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
public class OldLightingMixin {
	@Unique
	private static final CardinalLighting UNSHADED = new CardinalLighting(1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F);

	@ModifyReturnValue(method = "cardinalLighting", at = @At("RETURN"))
	private CardinalLighting afterburner$unshaded(CardinalLighting lighting) {
		return TerrainExtras.unshaded() ? UNSHADED : lighting;
	}
}
