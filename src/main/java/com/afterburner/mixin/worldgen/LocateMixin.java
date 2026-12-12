package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.StructureSearch;
import com.google.common.base.Stopwatch;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Pair;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagKeyArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.LocateCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

@Mixin(LocateCommand.class)
public abstract class LocateMixin {
	@Invoker("getHolders")
	static Optional<? extends HolderSet.ListBacked<Structure>> afterburner$holders(ResourceOrTagKeyArgument.Result<Structure> resourceOrTag,
			Registry<Structure> registry) {
		throw new AssertionError();
	}

	@WrapMethod(method = "locateStructure")
	private static int afterburner$searchOffThread(CommandSourceStack source, ResourceOrTagKeyArgument.Result<Structure> resourceOrTag,
			Operation<Integer> original) {
		if (MixinFailures.failed(Features.ASYNC_STRUCTURE_SEARCH)) return original.call(source, resourceOrTag);
		ServerLevel level = source.getLevel();
		Optional<? extends HolderSet.ListBacked<Structure>> target = afterburner$holders(resourceOrTag, level.registryAccess().lookupOrThrow(Registries.STRUCTURE));
		if (!source.isPlayer() || target.isEmpty()) return original.call(source, resourceOrTag);
		BlockPos sourcePos = BlockPos.containing(source.getPosition());
		Stopwatch stopwatch = Stopwatch.createStarted(Util.TICKER);
		HolderSet<Structure> structures = target.get();
		StructureSearch.<Pair<BlockPos, Holder<Structure>>>run(level,
				() -> level.getChunkSource().getGenerator().findNearestMapStructure(level, structures, sourcePos, 100, false), nearest -> {
					stopwatch.stop();
					if (nearest == null) {
						source.sendFailure(Component.translatableEscape("commands.locate.structure.not_found", resourceOrTag.asPrintable()));
					} else {
						LocateCommand.showLocateResult(source, resourceOrTag, sourcePos, nearest, "commands.locate.structure.success", false, stopwatch.elapsed());
					}
				});
		return 1;
	}
}
