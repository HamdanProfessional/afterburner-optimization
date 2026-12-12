package com.afterburner.loader.legacy.runtime;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class LegacyShapes {
    private static final boolean ON = legacyJars();

    private LegacyShapes() {
    }

    public static boolean isOn() {
        return ON;
    }

    public static Function<BlockState, VoxelShape> wrap(final Block block, final Function<BlockState, VoxelShape> shapes) {
        if (!ON || shapes == null) {
            return shapes;
        }
        return state -> shapes.apply(state.getBlock() == block ? state : block.withPropertiesOf(state));
    }

    private static boolean legacyJars() {
        try {
            final Path dir = FMLPaths.MODSDIR.get().resolve("legacy");
            if (!Files.isDirectory(dir)) {
                return false;
            }
            try (Stream<Path> files = Files.list(dir)) {
                return files.anyMatch(file -> file.getFileName().toString().endsWith(".jar"));
            }
        } catch (final IOException | RuntimeException e) {
            return false;
        }
    }
}
