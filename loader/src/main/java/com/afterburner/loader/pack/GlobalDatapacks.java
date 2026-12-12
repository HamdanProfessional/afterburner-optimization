package com.afterburner.loader.pack;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.forge.HotWorldEntries;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class GlobalDatapacks {
    private static final String ID_PREFIX = "afterburner/datapacks/";
    private static final PackSource SOURCE = PackSource.create(name -> Component.translatable("pack.nameAndSource", name,
            Component.literal("datapacks/")).withStyle(ChatFormatting.GRAY), true);
    private static final Set<Path> REMOVED = ConcurrentHashMap.newKeySet();
    private static final Set<Path> REPORTED = ConcurrentHashMap.newKeySet();

    private GlobalDatapacks() {}

    public static Path directory() {
        return FMLPaths.GAMEDIR.get().resolve("datapacks");
    }

    public static void init() {
        AddPackFindersEvent.BUS.addListener(event -> {
            if (event.getPackType() == PackType.SERVER_DATA) {
                event.addRepositorySource(GlobalDatapacks::supply);
            }
        });
    }

    public static String packId(final Path path) {
        return ID_PREFIX + path.getFileName();
    }

    public static void hide(final Path path) {
        REMOVED.add(norm(path));
    }

    public static void unhide(final Path path) {
        REMOVED.remove(norm(path));
    }

    private static void supply(final Consumer<Pack> out) {
        final Path dir = directory();
        if (!Files.isDirectory(dir)) {
            return;
        }
        final List<Path> entries;
        try (Stream<Path> list = Files.list(dir)) {
            entries = list.filter(GlobalDatapacks::isPack).sorted().toList();
        } catch (final IOException e) {
            AfterburnerLoader.LOGGER.warn("Could not list {}", dir, e);
            return;
        }
        for (final Path path : entries) {
            if (!REMOVED.contains(norm(path))) {
                final Pack pack = create(path);
                if (pack != null) {
                    out.accept(pack);
                }
            }
        }
    }

    private static boolean isPack(final Path path) {
        if (Files.isDirectory(path)) {
            return Files.isRegularFile(path.resolve("pack.mcmeta"));
        }
        return Files.isRegularFile(path) && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip");
    }

    private static @Nullable Pack create(final Path path) {
        final String name = path.getFileName().toString();
        final PackLocationInfo location = new PackLocationInfo(packId(path), Component.literal(name), SOURCE, Optional.empty());
        final Pack.ResourcesSupplier resources = Files.isDirectory(path) ? new PathPackResources.PathResourcesSupplier(path)
                : new FilePackResources.FileResourcesSupplier(path);
        final Pack.Metadata metadata = Pack.readPackMetadata(location, resources,
                SharedConstants.getCurrentVersion().packVersion(PackType.SERVER_DATA), PackType.SERVER_DATA);
        if (metadata == null) {
            if (REPORTED.add(norm(path))) {
                AfterburnerLoader.LOGGER.warn("datapacks/{} has no usable pack.mcmeta, so no world loads it", name);
            }
            return null;
        }
        return new Pack(location, resources, metadata, new PackSelectionConfig(false, Pack.Position.TOP, false));
    }

    public static @Nullable String problem(final Path zip) {
        try (ZipFile file = new ZipFile(zip.toFile())) {
            if (file.getEntry("pack.mcmeta") == null) {
                return "it has no pack.mcmeta";
            }
            for (final Enumeration<? extends ZipEntry> entries = file.entries(); entries.hasMoreElements(); ) {
                if (entries.nextElement().getName().startsWith("data/")) {
                    return null;
                }
            }
            return "it has no data folder (it may be a resource pack)";
        } catch (final IOException e) {
            return "it is not a zip file";
        }
    }

    public static List<String> addLive(final MinecraftServer server, final Path path) throws Exception {
        final PackRepository repository = server.getPackRepository();
        repository.reload();
        final String id = packId(path);
        if (!repository.isAvailable(id)) {
            throw new IllegalStateException("this game can't read it as a datapack (see the log)");
        }
        final List<String> warnings = new ArrayList<>();
        final Set<String> files = dataFiles(path);
        if (!files.isEmpty()) {
            warnings.addAll(HotWorldEntries.apply(server, id, files).warnings());
        }
        final List<String> selected = new ArrayList<>(repository.getSelectedIds());
        if (!selected.contains(id)) {
            selected.add(id);
        }
        server.reloadResources(selected).get(10, TimeUnit.MINUTES);
        HotWorldEntries.afterReload(server);
        return warnings;
    }

    public static void removeLive(final MinecraftServer server) throws Exception {
        final PackRepository repository = server.getPackRepository();
        repository.reload();
        server.reloadResources(new ArrayList<>(repository.getSelectedIds())).get(10, TimeUnit.MINUTES);
    }

    private static Set<String> dataFiles(final Path path) throws IOException {
        final Set<String> files = new HashSet<>();
        if (Files.isDirectory(path)) {
            final Path data = path.resolve("data");
            if (Files.isDirectory(data)) {
                try (Stream<Path> walk = Files.walk(data)) {
                    walk.filter(file -> Files.isRegularFile(file) && file.toString().endsWith(".json"))
                            .forEach(file -> files.add(path.relativize(file).toString().replace('\\', '/')));
                }
            }
            return files;
        }
        try (ZipFile zip = new ZipFile(path.toFile())) {
            for (final Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements(); ) {
                final String name = entries.nextElement().getName();
                if (name.startsWith("data/") && name.endsWith(".json")) {
                    files.add(name);
                }
            }
        }
        return files;
    }

    private static Path norm(final Path path) {
        return path.toAbsolutePath().normalize();
    }
}
