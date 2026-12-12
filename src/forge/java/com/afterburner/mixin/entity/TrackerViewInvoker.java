package com.afterburner.mixin.entity;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface TrackerViewInvoker {
	@Invoker("getPlayerViewDistance")
	int afterburner$viewDistance(ServerPlayer player);
}
