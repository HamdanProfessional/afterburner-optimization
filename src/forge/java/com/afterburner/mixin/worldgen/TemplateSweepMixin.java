package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.TemplateCache;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

@Mixin(MinecraftServer.class)
public abstract class TemplateSweepMixin {
	@Shadow
	public abstract StructureTemplateManager getStructureTemplateManager();

	@Shadow
	public abstract int getTickCount();

	@Inject(method = "tickServer", at = @At("TAIL"))
	private void afterburner$forgetIdleTemplates(BooleanSupplier haveTime, CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_TEMPLATES)) return;
		if (getTickCount() % 600 == 0) TemplateCache.forgetIdle((TemplateCache.Forgetting) getStructureTemplateManager());
	}
}
