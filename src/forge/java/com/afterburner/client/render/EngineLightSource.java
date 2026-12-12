package com.afterburner.client.render;

import com.afterburner.client.mixin.render.ReLightEngineAccessor;
import com.afterburner.client.mixin.render.ReLightStorageAccessor;
import com.afterburner.client.mixin.render.ReSkyMapAccessor;
import com.afterburner.client.mixin.render.ReVisibleMapAccessor;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import org.jspecify.annotations.Nullable;

public final class EngineLightSource implements LightRefs.Source {
	private @Nullable LayerLightSectionStorage<?> blockStorage, skyStorage;
	private @Nullable DataLayerStorageMap<?> blockMap, skyMap;
	private @Nullable Long2IntOpenHashMap topSections;
	private int lowestY;

	public boolean pin(LevelLightEngine engine) {
		blockStorage = skyStorage = null;
		blockMap = skyMap = null;
		topSections = null;
		if (!(engine instanceof ReLightEngineAccessor access)) return false;
		LightEngine<?, ?> block = access.afterburner$blockEngine(), sky = access.afterburner$skyEngine();
		if (block != null) {
			if (!(block instanceof ReLightStorageAccessor b)) return false;
			blockStorage = b.afterburner$storage();
			if (!(blockStorage instanceof ReVisibleMapAccessor v)) return false;
			blockMap = v.afterburner$visible();
		}
		if (sky != null) {
			if (!(sky instanceof ReLightStorageAccessor s)) return false;
			skyStorage = s.afterburner$storage();
			if (!(skyStorage instanceof ReVisibleMapAccessor v)) return false;
			skyMap = v.afterburner$visible();
			if (!(skyMap instanceof ReSkyMapAccessor m)) return false;
			topSections = m.afterburner$topSections();
			lowestY = m.afterburner$lowestY();
		}
		return true;
	}

	@Override
	public boolean hasBlock() {
		return blockMap != null;
	}

	@Override
	public boolean hasSky() {
		return skyMap != null;
	}

	@Override
	public @Nullable DataLayer block(long sectionNode) {
		return blockMap.getLayer(sectionNode);
	}

	@Override
	public @Nullable DataLayer sky(long sectionNode) {
		return skyMap.getLayer(sectionNode);
	}

	@Override
	public int skyTop(long zeroNode) {
		return topSections.get(zeroNode);
	}

	@Override
	public int skyLowestY() {
		return lowestY;
	}

	@Override
	public boolean stillVisible() {
		return (blockStorage == null || ((ReVisibleMapAccessor) blockStorage).afterburner$visible() == blockMap)
				&& (skyStorage == null || ((ReVisibleMapAccessor) skyStorage).afterburner$visible() == skyMap);
	}
}
