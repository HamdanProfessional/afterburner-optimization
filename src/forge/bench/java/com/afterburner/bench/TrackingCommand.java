package com.afterburner.bench;

import com.afterburner.Afterburner;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;

public final class TrackingCommand {
	private static final double MIN_PLAYER = 100, MAX_PLAYER = 220, MIN_MOB = 20, MAX_MOB = 300, SPEED = 0.25;
	private static final int Y = 200;
	private static final List<ServerPlayer> WALKERS = new ArrayList<>();
	private static final List<double[]> PATHS = new ArrayList<>();
	private static MinecraftServer server;
	private static boolean going;
	private static int step, every;
	private static Path file;

	private TrackingCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context,
			Commands.CommandSelection selection) {
		dispatcher.register(Commands.literal("afterburner-tracking").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("setup").then(Commands.argument("players", IntegerArgumentType.integer(1, 100))
						.then(Commands.argument("mobs", IntegerArgumentType.integer(0, 20000))
								.executes(c -> setup(c.getSource(), IntegerArgumentType.getInteger(c, "players"),
										IntegerArgumentType.getInteger(c, "mobs"))))))
				.then(Commands.literal("go").then(Commands.argument("every", IntegerArgumentType.integer(1))
						.then(Commands.argument("file", StringArgumentType.greedyString()).executes(c -> {
							every = IntegerArgumentType.getInteger(c, "every");
							file = Path.of(StringArgumentType.getString(c, "file"));
							step = 0;
							going = true;
							Afterburner.LOGGER.info("Tracking walk started with {} walkers", WALKERS.size());
							return 1;
						})))));
	}

	public static void init() {
		TickEvent.ServerTickEvent.Post.BUS.addListener(event -> {
			if (going) walk();
		});
	}

	private static int setup(CommandSourceStack source, int players, int mobs) {
		try {
			return place(source, players, mobs);
		} catch (RuntimeException e) {
			Afterburner.LOGGER.error("Tracking setup failed", e);
			throw e;
		}
	}

	private static int place(CommandSourceStack source, int players, int mobs) {
		server = source.getServer();
		ServerLevel level = server.overworld();
		Random random = new Random(20261031L);
		EntityType<?>[] types = {EntityTypes.COW, EntityTypes.CHICKEN, EntityTypes.PIG, EntityTypes.SHEEP, EntityTypes.VILLAGER};
		for (int i = 0; i < mobs; i++) {
			BlockPos pos = BlockPos.containing(random.nextDouble(MIN_MOB, MAX_MOB), Y, random.nextDouble(MIN_MOB, MAX_MOB));
			if (types[i % types.length].spawn(level, pos, EntitySpawnReason.COMMAND) instanceof Mob mob) {
				mob.setNoAi(true);
				mob.setNoGravity(true);
				mob.setPersistenceRequired();
			}
		}
		for (int i = 0; i < players; i++) {
			double[] path = {random.nextDouble(MIN_PLAYER, MAX_PLAYER), random.nextDouble(MIN_PLAYER, MAX_PLAYER),
					random.nextDouble(-1, 1), random.nextDouble(-1, 1)};
			double length = Math.hypot(path[2], path[3]);
			path[2] *= SPEED / length;
			path[3] *= SPEED / length;
			PATHS.add(path);
			WALKERS.add(BenchPlayer.join(server, level, new Vec3(path[0], Y + 5, path[1]), "Walker" + i));
		}
		source.sendSuccess(() -> Component.literal("Placed " + players + " walkers and " + mobs + " mobs"), true);
		return 1;
	}

	private static void walk() {
		step++;
		for (int i = 0; i < WALKERS.size(); i++) {
			ServerPlayer player = WALKERS.get(i);
			double[] p = PATHS.get(i);
			player.absSnapTo(bounce(p[0] + p[2] * step), Y + 5, bounce(p[1] + p[3] * step), player.getYRot(), player.getXRot());
			player.level().getChunkSource().move(player);
		}
		if (step % every == 0) dump();
	}

	private static double bounce(double v) {
		double span = MAX_PLAYER - MIN_PLAYER;
		double m = (v - MIN_PLAYER) % (2 * span);
		if (m < 0) m += 2 * span;
		return MIN_PLAYER + (m <= span ? m : 2 * span - m);
	}

	private static void dump() {
		StringBuilder out = new StringBuilder("step " + step + "\n");
		for (ServerPlayer player : WALKERS) {
			TreeSet<Integer> ids = new TreeSet<>();
			server.overworld().getChunkSource().chunkMap.forEachEntityTrackedBy(player, e -> ids.add(e.getId()));
			out.append(player.getPlainTextName()).append(' ').append(ids.size()).append(' ').append(ids).append('\n');
		}
		try {
			Files.writeString(file, out.toString(), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
