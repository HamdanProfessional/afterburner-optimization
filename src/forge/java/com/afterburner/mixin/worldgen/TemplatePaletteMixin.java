package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;

@Mixin(StructureTemplate.Palette.class)
public abstract class TemplatePaletteMixin {
	@WrapMethod(method = "blocks(Lnet/minecraft/world/level/block/Block;)Ljava/util/List;")
	private List<StructureTemplate.StructureBlockInfo> afterburner$oneAtATime(Block filter, Operation<List<StructureTemplate.StructureBlockInfo>> original) {
		if (MixinFailures.failed(Features.PARALLEL_WORLDGEN)) return original.call(filter);
		synchronized (this) {
			return original.call(filter);
		}
	}

	@WrapMethod(method = "jigsaws")
	private List<StructureTemplate.JigsawBlockInfo> afterburner$jigsawsOneAtATime(Operation<List<StructureTemplate.JigsawBlockInfo>> original) {
		if (MixinFailures.failed(Features.PARALLEL_WORLDGEN)) return original.call();
		synchronized (this) {
			return original.call();
		}
	}
}
