package com.afterburner.client.mixin.render;

import com.afterburner.client.render.BakedChests;
import net.minecraft.world.level.block.entity.ChestLidController;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ChestLidController.class)
public class ChestLidControllerMixin implements BakedChests.Lid {
	@Shadow
	private boolean shouldBeOpen;
	@Shadow
	private float openness;
	@Shadow
	private float oOpenness;

	@Override
	public boolean afterburner$still() {
		return !shouldBeOpen && openness == 0.0f && oOpenness == 0.0f;
	}
}
