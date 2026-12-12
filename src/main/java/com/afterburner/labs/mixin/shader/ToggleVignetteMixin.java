package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackToggles;
import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Hud.class)
public class ToggleVignetteMixin {
	@WrapMethod(method = "extractVignette")
	private void afterburner$vignette(GuiGraphicsExtractor graphics, @Nullable Entity camera, Operation<Void> original) {
		if (PackToggles.of(Shaderpacks.loaded()).vignette()) original.call(graphics, camera);
	}
}
