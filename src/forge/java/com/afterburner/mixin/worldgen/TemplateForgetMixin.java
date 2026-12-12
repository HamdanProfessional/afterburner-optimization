package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.TemplateCache;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.Optional;

@Mixin(StructureTemplateManager.class)
public abstract class TemplateForgetMixin implements TemplateCache.Forgetting {
	@Shadow
	@Final
	private Map<Identifier, Optional<StructureTemplate>> structureRepository;
	@Unique
	private final Map<Identifier, Long> afterburner$lastUsed = TemplateCache.newUseMap();

	@Inject(method = "get", at = @At("HEAD"))
	private void afterburner$used(Identifier id, CallbackInfoReturnable<Optional<StructureTemplate>> cir) {
		if (MixinFailures.failed(Features.IDLE_TEMPLATES)) return;
		afterburner$lastUsed.put(id, System.nanoTime());
	}

	@Inject(method = "getOrCreate", at = @At("RETURN"))
	private void afterburner$made(Identifier id, CallbackInfoReturnable<StructureTemplate> cir) {
		if (MixinFailures.failed(Features.IDLE_TEMPLATES)) return;
		if (cir.getReturnValue().getSize().getX() == 0) ((TemplateCache.Edited) cir.getReturnValue()).afterburner$markEdited();
	}

	@Override
	public Map<Identifier, Optional<StructureTemplate>> afterburner$templates() {
		return structureRepository;
	}

	@Override
	public Map<Identifier, Long> afterburner$lastUsed() {
		return afterburner$lastUsed;
	}
}
