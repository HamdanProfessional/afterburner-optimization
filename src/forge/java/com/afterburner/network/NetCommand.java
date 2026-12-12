package com.afterburner.network;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Comparator;
import java.util.List;

public final class NetCommand {
	private static final int ROWS = 10;

	private NetCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("afterburner")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("net")
						.executes(c -> summary(c.getSource()))
						.then(Commands.argument("player", StringArgumentType.word())
								.suggests((c, b) -> {
									c.getSource().getServer().getPlayerList().getPlayers().forEach(p -> b.suggest(p.getGameProfile().getName()));
									return b.buildFuture();
								})
								.executes(c -> detail(c.getSource(), StringArgumentType.getString(c, "player"))))));
	}

	private static int summary(CommandSourceStack source) {
		long now = System.currentTimeMillis() / 1000;
		List<ServerPlayer> players = source.getServer().getPlayerList().getPlayers();
		if (players.isEmpty()) source.sendSuccess(() -> Component.literal("No players online."), false);
		for (ServerPlayer player : players) {
			NetMeter.Stats stats = NetMeter.of(player.connection.getConnection().channel());
			String line;
			if (stats == null) {
				line = player.getGameProfile().getName() + ": nothing counted yet";
			} else {
				long recent = 0, wire = 0;
				for (NetMeter.Kind kind : stats.kinds()) {
					recent += kind.recent(now);
					wire += kind.wire();
				}
				line = player.getGameProfile().getName() + ": " + rate(recent) + " now, " + size(wire) + " since joining";
			}
			source.sendSuccess(() -> Component.literal(line), false);
			if (players.size() <= 2 && stats != null) detail(source, player.getGameProfile().getName());
		}
		return players.size();
	}

	private static int detail(CommandSourceStack source, String name) {
		ServerPlayer player = source.getServer().getPlayerList().getPlayerByName(name);
		NetMeter.Stats stats = player == null ? null : NetMeter.of(player.connection.getConnection().channel());
		if (stats == null) {
			source.sendFailure(Component.literal(player == null ? "No player " + name + " online." : name + ": nothing counted yet."));
			return 0;
		}
		long now = System.currentTimeMillis() / 1000;
		List<NetMeter.Kind> kinds = stats.kinds();
		kinds.sort(Comparator.comparingLong(NetMeter.Kind::wire).reversed());
		long wire = 0, raw = 0, recent = 0;
		for (NetMeter.Kind kind : kinds) {
			wire += kind.wire();
			raw += kind.raw();
			recent += kind.recent(now);
		}
		long total = wire, seconds = Math.max(1, (System.currentTimeMillis() - stats.since) / 1000);
		String head = name + ": " + rate(recent) + " over the last " + NetMeter.WINDOW + " s, " + rate(total / seconds) + " on average, "
				+ size(wire) + " sent (" + size(raw) + " before packing)";
		source.sendSuccess(() -> Component.literal(head), false);
		for (int i = 0; i < Math.min(ROWS, kinds.size()); i++) {
			NetMeter.Kind kind = kinds.get(i);
			String line = String.format("  %-34s %5.1f%%  %8d packets  %s (%s before packing)", kind.name(),
					total == 0 ? 0.0 : 100.0 * kind.wire() / total, kind.count(), size(kind.wire()), size(kind.raw()));
			source.sendSuccess(() -> Component.literal(line), false);
		}
		if (NetMeter.SPLIT_LIGHT && NetMeter.SPLIT_COUNT.sum() > 0) {
			String split = String.format("  chunk packets, split (%d counted, all players): blocks %s -> %s packed, light %s -> %s packed (light is %.1f%% of the packed bytes); at level 9 together %s instead of %s",
					NetMeter.SPLIT_COUNT.sum(), size(NetMeter.BLOCKS_RAW.sum()), size(NetMeter.BLOCKS_PACKED.sum()),
					size(NetMeter.LIGHT_RAW.sum()), size(NetMeter.LIGHT_PACKED.sum()),
					100.0 * NetMeter.LIGHT_PACKED.sum() / (NetMeter.LIGHT_PACKED.sum() + NetMeter.BLOCKS_PACKED.sum()),
					size(NetMeter.LIGHT_BEST.sum() + NetMeter.BLOCKS_BEST.sum()), size(NetMeter.LIGHT_PACKED.sum() + NetMeter.BLOCKS_PACKED.sum()));
			source.sendSuccess(() -> Component.literal(split), false);
		}
		return kinds.size();
	}

	private static String rate(long windowBytes) {
		return String.format("%.1f KB/s", windowBytes / 1024.0 / NetMeter.WINDOW);
	}

	private static String size(long bytes) {
		return bytes >= 1 << 20 ? String.format("%.2f MB", bytes / 1048576.0) : String.format("%.1f KB", bytes / 1024.0);
	}
}
