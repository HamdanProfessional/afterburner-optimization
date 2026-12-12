package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.TemplateCache;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Map;
import java.util.Optional;

@Mixin(StructureTemplateManager.class)
public abstract class TemplateForgetMixin implements TemplateCache.Forgetting {
	@Shadow
	@Final
	private Map<Identifier, Optional<StructureTemplate>> structureRepository;
	@Unique
	private final Map<Identifier, Long> afterburner$lastUsed = TemplateCache.newUseMap();

	@ModifyVariable(method = "get", at = @At("HEAD"), argsOnly = true)
	private Identifier afterburner$used(Identifier id) {
		if (MixinFailures.failed(Features.IDLE_TEMPLATES)) return id;
		afterburner$lastUsed.put(id, System.nanoTime());
		return id;
	}

	@ModifyReturnValue(method = "getOrCreate", at = @At("RETURN"))
	private StructureTemplate afterburner$made(StructureTemplate template) {
		if (MixinFailures.failed(Features.IDLE_TEMPLATES)) return template;
		if (template.getSize().getX() == 0) ((TemplateCache.Edited) template).afterburner$markEdited();
		return template;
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
