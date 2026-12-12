package com.afterburner.client.network;

import com.afterburner.client.mixin.network.ResolverAccessor;
import com.google.common.net.InetAddresses;
import io.netty.channel.ChannelFuture;
import net.minecraft.client.multiplayer.resolver.AddressCheck;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.EventLoopGroupHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public final class ServerListSpeed {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	public static final long TIMEOUT_MS = Long.getLong("afterburner.pingTimeoutMs", 0L);
	public static final int THREADS = Integer.getInteger("afterburner.pingThreads", Math.max(5, Math.min(16, 4 * Runtime.getRuntime().availableProcessors())));
	private static final boolean CHECK = Boolean.getBoolean("afterburner.checkServerList");

	private ServerListSpeed() {
	}

	public static Optional<ResolvedServerAddress> resolve(ServerNameResolver resolver, ServerAddress address, Supplier<Optional<ResolvedServerAddress>> vanilla) {
		String host = address.getHost();
		if (host.isEmpty() || !InetAddresses.isInetAddress(host)) return vanilla.get();
		long t0 = System.nanoTime();
		Optional<ResolvedServerAddress> fast = resolveLiteral(resolver, address);
		long t1 = System.nanoTime();
		if (!CHECK) return fast;
		Optional<ResolvedServerAddress> slow = vanilla.get();
		long t2 = System.nanoTime();
		boolean same = slow.isPresent() == fast.isPresent() && (slow.isEmpty() || slow.get().asInetSocketAddress().equals(fast.get().asInetSocketAddress()));
		if (same) {
			LOGGER.info("[Afterburner] server list check: {} resolved the same; fast {} ms, vanilla {} ms", host, (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000);
		} else {
			LOGGER.error("[Afterburner] server list check: {} differs: fast {} vanilla {}", host, fast, slow);
		}
		return slow;
	}

	private static Optional<ResolvedServerAddress> resolveLiteral(ServerNameResolver resolver, ServerAddress address) {
		ResolverAccessor access = (ResolverAccessor) resolver;
		AddressCheck check = access.afterburner$addressCheck();
		Optional<ResolvedServerAddress> resolved = access.afterburner$resolver().resolve(address);
		if ((resolved.isEmpty() || check.isAllowed(resolved.get())) && check.isAllowed(address)) return resolved;
		return Optional.empty();
	}

	public static Connection connect(InetSocketAddress address, EventLoopGroupHolder holder) {
		Connection connection = new Connection(PacketFlow.CLIENTBOUND);
		ChannelFuture connect = Connection.connect(address, holder, connection);
		var timer = connect.channel().eventLoop().schedule(() -> {
			if (!connect.isDone()) connect.channel().close();
		}, TIMEOUT_MS, TimeUnit.MILLISECONDS);
		connect.addListener(done -> timer.cancel(false));
		connect.syncUninterruptibly();
		return connection;
	}
}
