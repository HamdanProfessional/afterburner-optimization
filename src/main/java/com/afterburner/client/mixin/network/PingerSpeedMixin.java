package com.afterburner.client.mixin.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.network.ServerListSpeed;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import net.minecraft.network.Connection;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.util.debugchart.LocalSampleLogger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.net.InetSocketAddress;
import java.util.Optional;

@Mixin(ServerStatusPinger.class)
public abstract class PingerSpeedMixin {
	@WrapOperation(method = "pingServer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/resolver/ServerNameResolver;resolveAddress(Lnet/minecraft/client/multiplayer/resolver/ServerAddress;)Ljava/util/Optional;"))
	private Optional<ResolvedServerAddress> afterburner$skipSrvForIps(ServerNameResolver resolver, ServerAddress address, Operation<Optional<ResolvedServerAddress>> original) {
		if (MixinFailures.failed(Features.SERVER_LIST_SPEED)) return original.call(resolver, address);
		return ServerListSpeed.resolve(resolver, address, () -> original.call(resolver, address));
	}

	@WrapOperation(method = "pingServer", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/network/Connection;connectToServer(Ljava/net/InetSocketAddress;Lnet/minecraft/server/network/EventLoopGroupHolder;Lnet/minecraft/util/debugchart/LocalSampleLogger;)Lnet/minecraft/network/Connection;"))
	private Connection afterburner$giveUpSooner(InetSocketAddress address, EventLoopGroupHolder holder, LocalSampleLogger logger, Operation<Connection> original) {
		if (logger != null || ServerListSpeed.TIMEOUT_MS <= 0 || MixinFailures.failed(Features.SERVER_LIST_SPEED)) return original.call(address, holder, logger);
		return ServerListSpeed.connect(address, holder);
	}
}
