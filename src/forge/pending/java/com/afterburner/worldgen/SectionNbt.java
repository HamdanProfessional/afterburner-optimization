package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.Strategy;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.LongStream;

public final class SectionNbt {
	private static final ConcurrentHashMap<BlockState, Tag> STATE_TAGS = new ConcurrentHashMap<>();
	private static final ConcurrentHashMap<Holder<Biome>, Tag> BIOME_TAGS = new ConcurrentHashMap<>();

	private SectionNbt() {
	}

	public static @Nullable CompoundTag blockStates(PalettedContainer<BlockState> container, Strategy<BlockState> strategy) {
		PalettedContainerRO.PackedData<BlockState> packed = container.pack(strategy);
		ListTag palette = new ListTag();
		List<BlockState> entries = packed.paletteEntries();
		for (int i = 0, n = entries.size(); i < n; i++) {
			BlockState state = entries.get(i);
			Tag tag = STATE_TAGS.get(state);
			if (tag == null) {
				Optional<Tag> made = BlockState.CODEC.encodeStart(NbtOps.INSTANCE, state).result();
				if (made.isEmpty()) return null;
				tag = made.get();
				STATE_TAGS.putIfAbsent(state, tag);
			}
			palette.add(tag.copy());
		}
		return finish(palette, packed.storage());
	}

	public static @Nullable CompoundTag biomes(PalettedContainerRO<Holder<Biome>> container, Strategy<Holder<Biome>> strategy) {
		PalettedContainerRO.PackedData<Holder<Biome>> packed = container.pack(strategy);
		ListTag palette = new ListTag();
		List<Holder<Biome>> entries = packed.paletteEntries();
		for (int i = 0, n = entries.size(); i < n; i++) {
			Holder<Biome> biome = entries.get(i);
			Tag tag = BIOME_TAGS.get(biome);
			if (tag == null) {
				if (biome.kind() != Holder.Kind.REFERENCE) return null;
				Optional<ResourceKey<Biome>> key = biome.unwrapKey();
				if (key.isEmpty()) return null;
				tag = StringTag.valueOf(key.get().identifier().toString());
				BIOME_TAGS.putIfAbsent(biome, tag);
			}
			palette.add(tag);
		}
		return finish(palette, packed.storage());
	}

	private static CompoundTag finish(ListTag palette, Optional<LongStream> storage) {
		CompoundTag tag = new CompoundTag();
		tag.put("palette", palette);
		if (storage.isPresent()) tag.put("data", new LongArrayTag(storage.get().toArray()));
		return tag;
	}

	public static boolean sameAsGame(@Nullable Tag ours, Tag game) {
		return ours != null && ours.equals(game);
	}

	public static void log(String what, Tag ours, Tag game) {
		Afterburner.LOGGER.warn("Section tag check: {} differs. Ours {} Game {}", what, ours, game);
	}
}
