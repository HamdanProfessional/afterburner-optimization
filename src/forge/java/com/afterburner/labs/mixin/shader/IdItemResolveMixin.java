package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.ItemIdHolder;
import com.afterburner.labs.shaderpack.game.PackIds;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
public class IdItemResolveMixin {
	@Inject(method = "updateForTopItem", at = @At("RETURN"))
	private void afterburner$itemField(ItemStackRenderState output, ItemStack item, ItemDisplayContext displayContext, @Nullable Level level,
			@Nullable ItemOwner owner, int seed, CallbackInfo ci) {
		if (PackIds.active()) ((ItemIdHolder) output).afterburner$setItemField(item.isEmpty() ? 0 : PackIds.itemField(item.getItem()));
	}
}
