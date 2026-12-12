package com.afterburner.bench;

import com.afterburner.Afterburner;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraftforge.event.TickEvent;

public final class PingCommand {
	private static final class FakeConnection extends Connection {
		final EmbeddedChannel channel;

		FakeConnection() {
			super(PacketFlow.SERVERBOUND);
			channel = new EmbeddedChannel(this);
		}

		@Override
		public void setReadOnly() {
		}

		@Override
		public void handleDisconnection() {
		}

		@Override
		public <T extends PacketListener> void setupInboundProtocol(net.minecraft.network.ProtocolInfo<T> info, T listener) {
		}
	}

	private static MinecraftServer server;
	private static ServerPlayer player;
	private static FakeConnection connection;
	private static CommandSourceStack source;
	private static long started;
	private static boolean sent;
	private static boolean registered;

	private PingCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context,
			Commands.CommandSelection selection) {
		dispatcher.register(Commands.literal("afterburner-pingtest")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(c -> start(c.getSource())));
		if (!registered) {
			registered = true;
			TickEvent.ServerTickEvent.Pre.BUS.addListener(e -> tick());
		}
	}

	private static int start(CommandSourceStack src) {
		if (player != null) {
			src.sendFailure(Component.literal("A ping test is already running."));
			return 0;
		}
		source = src;
		server = src.getServer();
		GameProfile profile = new GameProfile(UUIDUtil.createOfflinePlayerUUID("Tst_ping"), "Tst_ping");
		player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
		connection = new FakeConnection();
		server.getPlayerList().placeNewPlayer(connection, player, new CommonListenerCookie(profile, 0, ClientInformation.createDefault(), false));
		started = System.currentTimeMillis();
		sent = false;
		src.sendSuccess(() -> Component.literal("Ping test started: the first keep-alive comes after 15 seconds."), false);
		return 1;
	}

	private static void tick() {
		if (player == null || sent) return;
		player.connection.tick();
		connection.tick();
		for (Object message : connection.channel.outboundMessages()) {
			if (message instanceof ClientboundKeepAlivePacket challenge) {
				sent = true;
				long id = challenge.getId();
				Thread answer = new Thread(() -> {
					ServerboundKeepAlivePacket reply = new ServerboundKeepAlivePacket(id);
					try {
						Thread.sleep(400);
					} catch (InterruptedException e) {
						return;
					}
					server.execute(() -> finish(reply));
				}, "Afterburner ping test");
				answer.setDaemon(true);
				answer.start();
				return;
			}
		}
		if (System.currentTimeMillis() - started > 60_000) {
			finish(null);
		}
	}

	private static void finish(ServerboundKeepAlivePacket reply) {
		if (reply != null) player.connection.handleKeepAlive(reply);
		int latency = player.connection.latency();
		String text = reply == null ? "Ping test: the server never sent a keep-alive."
				: "Ping test: the answer was held 400 ms before the main thread saw it; the server recorded a ping of " + latency
				+ " ms (about 100 without accurate ping, about 0 with it).";
		Afterburner.LOGGER.info(text);
		source.sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GREEN), false);
		server.getPlayerList().remove(player);
		player = null;
		connection = null;
	}
}
