package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;

public final class LegacyColorHandlers {
    private static final int TINT_COUNT = 4;
    private static final Set<Class<?>> WARNED_BLOCKS = ConcurrentHashMap.newKeySet();

    private LegacyColorHandlers() {
    }

    public static void blockColor(final RegisterColorHandlersEvent.Block event, final LegacyBlockColor color,
            final Block... blocks) {
        event.getBlockColors().register(blockTintSources(color), blocks);
    }

    public static void blockColors(final BlockColors colors, final LegacyBlockColor color, final Block... blocks) {
        colors.register(blockTintSources(color), blocks);
    }

    private static List<BlockTintSource> blockTintSources(final LegacyBlockColor color) {
        if (color == null) {
            return List.of();
        }
        final List<BlockTintSource> sources = new ArrayList<>(TINT_COUNT);
        for (int index = 0; index < TINT_COUNT; index++) {
            sources.add(new LegacyBlockTintSource(color, index));
        }
        return List.copyOf(sources);
    }

    private record LegacyBlockTintSource(LegacyBlockColor color, int index) implements BlockTintSource {
        @Override
        public int color(final BlockState state) {
            return call(state, null, null);
        }

        @Override
        public int colorInWorld(final BlockState state, final BlockAndTintGetter level, final BlockPos pos) {
            return call(state, level, pos);
        }

        @Override
        public int colorAsTerrainParticle(final BlockState state, final BlockAndTintGetter level, final BlockPos pos) {
            return call(state, level, pos);
        }

        private int call(final BlockState state, final BlockAndTintGetter level, final BlockPos pos) {
            try {
                return 0xFF000000 | color.getColor(state, level, pos, index);
            } catch (final VirtualMachineError error) {
                throw error;
            } catch (final Throwable failure) {
                if (WARNED_BLOCKS.add(color.getClass())) {
                    LegacyEvents.LOGGER.warn("block colour callback {} threw; it returns -1 (untinted) from now on: {}",
                            color.getClass().getName(), failure.toString());
                }
                return -1;
            }
        }
    }

    private static volatile LegacyItemColors itemColors;

    public static LegacyItemColors itemColorsOf(final net.minecraft.client.Minecraft minecraft) {
        return itemColors();
    }

    public static LegacyItemColors itemColorsField(final net.minecraft.client.Minecraft minecraft) {
        return itemColors();
    }

    private static LegacyItemColors itemColors() {
        LegacyItemColors colors = itemColors;
        if (colors == null) {
            synchronized (LegacyColorHandlers.class) {
                colors = itemColors;
                if (colors == null) {
                    colors = new LegacyItemColors();
                    itemColors = colors;
                }
            }
        }
        return colors;
    }
}
