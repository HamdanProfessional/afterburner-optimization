package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.client.renderer.texture.atlas.sources.DirectoryLister;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(SpriteSourceList.class)
public class ChestAtlasMixin {
	@org.spongepowered.asm.mixin.Unique
	private static final ResourceLocation BLOCKS = ResourceLocation.withDefaultNamespace("blocks");

	@ModifyArg(method = "load", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/atlas/SpriteSourceList;<init>(Ljava/util/List;)V"))
	private static List<SpriteSource> afterburner$chestTextures(List<SpriteSource> sources, @Local(argsOnly = true) ResourceLocation atlas) {
		if (!BLOCKS.equals(atlas) || MixinFailures.failed(Features.BAKED_CHESTS)) return sources;
		List<SpriteSource> more = new ArrayList<>(sources);
		more.add(new DirectoryLister("entity/chest", "entity/chest/"));
		more.add(new DirectoryLister("entity/shulker", "entity/shulker/"));
		more.add(new DirectoryLister("entity/decorated_pot", "entity/decorated_pot/"));
		return more;
	}
}
