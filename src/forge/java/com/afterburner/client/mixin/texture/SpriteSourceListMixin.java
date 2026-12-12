package com.afterburner.client.mixin.texture;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.texture.AtlasProbe;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(SpriteSourceList.class)
public class SpriteSourceListMixin {
	@WrapMethod(method = "list")
	private List<SpriteSource.Loader> afterburner$probe(ResourceManager manager, Operation<List<SpriteSource.Loader>> original) {
		if (MixinFailures.failed(Features.TEXTURE_CAP)) return original.call(manager);
		AtlasProbe.building(new AtlasProbe());
		try {
			return original.call(manager);
		} finally {
			AtlasProbe.building(null);
		}
	}

	@WrapOperation(method = "lambda$list$0", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/texture/atlas/SpriteSource;run(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/client/renderer/texture/atlas/SpriteSource$Output;Ljava/util/Set;)V"))
	private static void afterburner$output(SpriteSource source, ResourceManager manager, SpriteSource.Output output, java.util.Set<?> metadata, Operation<Void> original) {
		AtlasProbe probe = AtlasProbe.building();
		original.call(source, manager, probe == null ? output : probe.output(output), metadata);
	}
}
