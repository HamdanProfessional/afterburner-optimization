package com.afterburner.network;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.Map;

public final class SlowCommand {
	private SlowCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("afterburner")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("slow")
						.executes(c -> list(c.getSource()))
						.then(Commands.literal("remove")
								.then(Commands.argument("player", StringArgumentType.word())
										.executes(c -> remove(c.getSource(), StringArgumentType.getString(c, "player")))))
						.then(Commands.argument("player", StringArgumentType.word())
								.executes(c -> add(c.getSource(), StringArgumentType.getString(c, "player"), SlowLinks.DISTANCE))
								.then(Commands.argument("distance", IntegerArgumentType.integer(2, 32))
										.executes(c -> add(c.getSource(), StringArgumentType.getString(c, "player"),
												IntegerArgumentType.getInteger(c, "distance")))))));
	}

	private static int list(CommandSourceStack source) {
		Map<String, Integer> named = SlowLinks.named();
		if (named.isEmpty()) source.sendSuccess(() -> Component.literal("No players listed. Others are put on it when their connection backs up."), false);
		named.forEach((name, distance) -> source.sendSuccess(() -> Component.literal(name + ": view distance " + distance), false));
		return named.size();
	}

	private static int add(CommandSourceStack source, String name, int distance) {
		SlowLinks.add(name, distance);
		source.sendSuccess(() -> Component.literal(name + " now gets view distance " + distance + " and the strongest packing."), true);
		return 1;
	}

	private static int remove(CommandSourceStack source, String name) {
		if (!SlowLinks.remove(name)) {
			source.sendFailure(Component.literal(name + " is not listed."));
			return 0;
		}
		source.sendSuccess(() -> Component.literal(name + " is back to the normal view distance."), true);
		return 1;
	}
}
