package com.afterburner.mixin.advancement;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.advancement.InventoryTriggerIndex;
import com.afterburner.advancement.TriggerCache;
import net.minecraft.advancements.predicates.entity.EntityPredicate;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Mixin(InventoryChangeTrigger.class)
public abstract class TbInventoryTriggerMixin {
	@Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V",
			at = @At("HEAD"), cancellable = true)
	private void afterburner$trigger(ServerPlayer player, Inventory inventory, ItemStack changed, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_INVENTORY_TRIGGER)) return;
		PlayerAdvancements advancements = player.getAdvancements();
		var map = advancements.getTriggerMapForType((InventoryChangeTrigger) (Object) this);
		ci.cancel();
		if (map == null || map.isEmpty()) return;
		TriggerCache cache = (TriggerCache) advancements;
		InventoryTriggerIndex index = cache.afterburner$index();
		if (index == null || index.source != map || index.version != cache.afterburner$version()) {
			index = new InventoryTriggerIndex(map, cache.afterburner$version());
			cache.afterburner$index(index);
		}
		Supplier<LootContext> context = () -> EntityPredicate.createContext(player, player);
		List<PlayerAdvancements.TriggerInstanceKey> matched = index.collect(inventory, changed, context);
		if (InventoryTriggerIndex.CHECK) {
			List<PlayerAdvancements.TriggerInstanceKey> vanilla = InventoryTriggerIndex.vanilla(map, inventory, changed, context);
			InventoryTriggerIndex.check(matched, vanilla);
			matched = vanilla;
		}
		for (PlayerAdvancements.TriggerInstanceKey key : matched) {
			advancements.award(key.advancement(), key.criterion());
		}
	}
}
