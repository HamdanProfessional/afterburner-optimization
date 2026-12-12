package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.IdPalette;
import com.afterburner.labs.shaderpack.PackIdMaps;
import com.afterburner.labs.shaderpack.PackLoader;
import com.mojang.blaze3d.systems.RenderSystem;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public final class PackIds {
	private PackIds() {
	}

	private static boolean active;
	private static boolean hand;
	private static IdPalette palette = IdPalette.NONE;
	private static @Nullable PackIdMaps maps;
	private static int @Nullable [] blockFields;
	private static final Reference2IntOpenHashMap<EntityType<?>> ENTITY_FIELDS = new Reference2IntOpenHashMap<>();
	private static final Reference2IntOpenHashMap<Item> ITEM_FIELDS = new Reference2IntOpenHashMap<>();
	private static int currentPlayerField;
	private static int main, item;

	static void use(PackLoader.@Nullable Loaded pack, int @Nullable [] blockStates) {
		ENTITY_FIELDS.clear();
		ITEM_FIELDS.clear();
		main = 0;
		item = 0;
		hand = false;
		active = false;
		maps = null;
		blockFields = null;
		palette = IdPalette.NONE;
		currentPlayerField = 0;
		if (pack == null || !IdPalette.ENABLED) return;
		IdPalette p = pack.layout.ids();
		boolean entity = pack.layout.member("entityId") != null;
		boolean block = pack.layout.member("blockEntityId") != null;
		boolean items = pack.layout.member("currentRenderedItemId") != null;
		if (p.isEmpty() || !(entity || block || items)) return;
		palette = p;
		maps = pack.ids;
		Integer player = maps.entities.get("minecraft:current_player");
		if (player != null) currentPlayerField = p.entityField(player);
		if (block && blockStates != null) {
			int[] t = new int[blockStates.length];
			for (int i = 0; i < t.length; i++) t[i] = blockStates[i] == 0 ? 0 : p.blockField(blockStates[i] - 1);
			blockFields = t;
		}
		active = true;
	}

	public static boolean on() {
		return active && (RenderSystem.isRenderingLevel || hand);
	}

	public static boolean active() {
		return active;
	}

	public static void hand(boolean now) {
		hand = now && active;
	}

	public static int overlay(int overlay) {
		if (!on() || (main | item) == 0) return overlay;
		return IdPalette.withField(overlay, main | item << IdPalette.BITS);
	}

	public static int mainField() {
		return IdPalette.MOVING && on() ? main : 0;
	}

	public static int enter(EntityRenderState state) {
		int saved = main;
		if (on()) main = entityField(state);
		return saved;
	}

	public static int enter(BlockState state) {
		int saved = main;
		if (on()) {
			int[] t = blockFields;
			int at = t == null ? -1 : Block.BLOCK_STATE_REGISTRY.getId(state);
			main = at >= 0 && at < t.length ? t[at] : 0;
		}
		return saved;
	}

	public static void leave(int saved) {
		main = saved;
	}

	public static int enterItem(int field) {
		int saved = item;
		if (on()) item = field;
		return saved;
	}

	public static void leaveItem(int saved) {
		item = saved;
	}

	private static int entityField(EntityRenderState state) {
		if (currentPlayerField != 0 && state instanceof AvatarRenderState avatar) {
			var player = Minecraft.getInstance().player;
			if (player != null && avatar.id == player.getId()) return currentPlayerField;
		}
		EntityType<?> type = state.entityType;
		if (type == null) return 0;
		int f = ENTITY_FIELDS.getOrDefault(type, -1);
		if (f < 0) {
			Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
			Integer number = maps == null ? null : maps.entities.get(key.toString());
			f = number == null ? 0 : palette.entityField(number);
			ENTITY_FIELDS.put(type, f);
		}
		return f;
	}

	public static int itemField(Item it) {
		if (!active || it == null) return 0;
		int f = ITEM_FIELDS.getOrDefault(it, -1);
		if (f < 0) {
			Identifier key = BuiltInRegistries.ITEM.getKey(it);
			Integer number = maps == null ? null : maps.items.get(key.toString());
			f = number == null ? 0 : palette.itemField(number);
			ITEM_FIELDS.put(it, f);
		}
		return f;
	}
}
