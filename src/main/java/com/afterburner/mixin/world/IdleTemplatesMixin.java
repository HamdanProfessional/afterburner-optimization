package com.afterburner.mixin.world;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraft.world.gen.structure.template.TemplateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TemplateManager.class)
public abstract class IdleTemplatesMixin {
	@Unique
	private static final long AB$IDLE_MS = Long.getLong("afterburner.templateIdleSeconds", 300L) * 1000L;

	@Shadow
	@Final
	private Map<String, Template> templates;
	@Unique
	private final Map<String, Long> ab$lastAsked = new HashMap<>();
	@Unique
	private long ab$lastSweep;

	@Inject(method = "readTemplateFromStream", at = @At("TAIL"))
	private void ab$read(String id, InputStream stream, CallbackInfo ci) {
		ab$lastAsked.put(id, System.currentTimeMillis());
	}

	@Inject(method = "get", at = @At("HEAD"))
	private void ab$asked(@Nullable MinecraftServer server, ResourceLocation path, CallbackInfoReturnable<Template> cir) {
		long now = System.currentTimeMillis();
		String id = path.getPath();
		if (ab$lastAsked.containsKey(id)) ab$lastAsked.put(id, now);
		if (now - ab$lastSweep < Math.min(60_000L, AB$IDLE_MS)) return;
		ab$lastSweep = now;
		for (Iterator<Map.Entry<String, Long>> it = ab$lastAsked.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<String, Long> e = it.next();
			if (now - e.getValue() >= AB$IDLE_MS) {
				templates.remove(e.getKey());
				it.remove();
			}
		}
	}
}
