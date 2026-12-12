package com.afterburner.mixin.spawn;

import com.afterburner.spawn.SpawnCensus;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ServerLevel.class)
public abstract class EaLevelMixin implements SpawnCensus.Holder {
	@Unique
	private final Int2ObjectLinkedOpenHashMap<Entity> afterburner$census = new Int2ObjectLinkedOpenHashMap<>();

	@Override
	public Int2ObjectLinkedOpenHashMap<Entity> afterburner$census() {
		return afterburner$census;
	}
}
