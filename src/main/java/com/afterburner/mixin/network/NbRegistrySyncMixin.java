package com.afterburner.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.RegistrySyncCache;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.network.config.SynchronizeRegistriesTask;
import net.minecraft.server.packs.repository.KnownPack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Set;
import java.util.function.Consumer;

@Mixin(SynchronizeRegistriesTask.class)
public abstract class NbRegistrySyncMixin {
	@Shadow
	private LayeredRegistryAccess<RegistryLayer> registries;

	@WrapMethod(method = "sendRegistries")
	private void afterburner$cached(Consumer<Packet<?>> connection, Set<KnownPack> negotiatedPacks, Operation<Void> original) {
		if (MixinFailures.failed(Features.REGISTRY_SYNC_CACHE)) {
			original.call(connection, negotiatedPacks);
			return;
		}
		RegistrySyncCache.send(registries, negotiatedPacks, connection, sink -> original.call(sink, negotiatedPacks));
	}
}
