package com.afterburner.bench;

import com.afterburner.Afterburner;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class TerrainCommand {
	private static boolean running;

	private TerrainCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context,
			Commands.CommandSelection selection) {
		dispatcher.register(Commands.literal("afterburner-terrain")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.argument("radius", IntegerArgumentType.integer(1, 64))
						.then(Commands.argument("x", IntegerArgumentType.integer())
								.then(Commands.argument("z", IntegerArgumentType.integer())
										.executes(c -> run(c.getSource(), IntegerArgumentType.getInteger(c, "radius"),
												IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "z")))))));
	}

	private static int run(CommandSourceStack source, int radius, int cx, int cz) {
		if (running) {
			source.sendFailure(Component.literal("A terrain check is already running."));
			return 0;
		}
		running = true;
		ServerChunkCache chunks = source.getLevel().getChunkSource();
		int side = radius * 2 + 1;
		long start = System.nanoTime();
		List<CompletableFuture<ChunkResult<ChunkAccess>>> futures = new ArrayList<>();
		for (int dz = -radius; dz <= radius; dz++) {
			for (int dx = -radius; dx <= radius; dx++) {
				futures.add(chunks.getChunkFuture(cx + dx, cz + dz, ChunkStatus.TERRAIN, true));
			}
		}
		CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).whenCompleteAsync((ignored, error) -> {
			double seconds = (System.nanoTime() - start) / 1e9;
			running = false;
			if (error != null) {
				source.sendFailure(Component.literal("Terrain check failed: " + error));
				Afterburner.LOGGER.error("Terrain check failed", error);
				return;
			}
			long blocks = 1;
			long biomes = 1;
			int failed = 0;
			for (CompletableFuture<ChunkResult<ChunkAccess>> future : futures) {
				ChunkAccess chunk = future.join().orElse(null);
				if (chunk == null) {
					failed++;
					continue;
				}
				for (LevelChunkSection section : chunk.getSections()) {
					for (int y = 0; y < 16; y++) {
						for (int z = 0; z < 16; z++) {
							for (int x = 0; x < 16; x++) {
								BlockState state = section.getBlockState(x, y, z);
								blocks = blocks * 1_000_003L + Block.getId(state);
							}
						}
					}
					for (int y = 0; y < 4; y++) {
						for (int z = 0; z < 4; z++) {
							for (int x = 0; x < 4; x++) {
								Holder<Biome> biome = section.getNoiseBiome(x, y, z);
								biomes = biomes * 1_000_003L + biome.unwrapKey().map(k -> k.identifier().toString().hashCode()).orElse(0);
							}
						}
					}
				}
			}
			String line = "Terrain: " + side * side + " chunks in " + Reports.f2(seconds) + " s = " + Reports.f1(side * side / seconds)
					+ " chunks/s (around chunk " + cx + ", " + cz + "), blocks " + Long.toHexString(blocks) + ", biomes "
					+ Long.toHexString(biomes) + (failed > 0 ? ", " + failed + " failed" : "") + ", " + Reports.modsLine();
			source.sendSuccess(() -> Component.literal(line).withStyle(ChatFormatting.GOLD), true);
			Afterburner.LOGGER.info("Terrain check: {}", line);
		}, source.getServer());
		return 1;
	}
}
