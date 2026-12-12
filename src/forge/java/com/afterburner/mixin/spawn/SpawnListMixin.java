package com.afterburner.mixin.spawn;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.spawn.SpawnLists;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(NaturalSpawner.class)
public abstract class SpawnListMixin {
	@WrapMethod(method = "mobsAt")
	private static WeightedList<MobSpawnSettings.SpawnerData> afterburner$mobsAt(ServerLevel level, StructureManager structures, ChunkGenerator generator,
			MobCategory category, BlockPos pos, Operation<WeightedList<MobSpawnSettings.SpawnerData>> original) {
		if (MixinFailures.failed(Features.SPAWN_LISTS) || MixinFailures.failed(Features.FAST_SPAWNING)) return original.call(level, structures, generator, category, pos);
		WeightedList<MobSpawnSettings.SpawnerData> list = SpawnLists.mobsAt(level, structures, generator, category, pos);
		if (list == null) return original.call(level, structures, generator, category, pos);
		if (SpawnLists.CHECK) SpawnLists.check(list, original.call(level, structures, generator, category, pos), pos, category);
		return list;
	}
}
