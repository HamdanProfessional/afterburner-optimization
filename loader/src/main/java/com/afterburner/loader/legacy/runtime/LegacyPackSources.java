package com.afterburner.loader.legacy.runtime;

import com.afterburner.loader.legacy.LegacyDataFiles;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraftforge.event.AddPackFindersEvent;
import org.jspecify.annotations.Nullable;

public final class LegacyPackSources {
    private LegacyPackSources() {
    }

    public static void addRepositorySource(final AddPackFindersEvent event, final RepositorySource source) {
        event.addRepositorySource(event.getPackType() == PackType.SERVER_DATA ? migrating(source) : source);
    }

    private static RepositorySource migrating(final RepositorySource source) {
        return consumer -> source.loadPacks(pack -> consumer.accept(migrating(pack)));
    }

    private static Pack migrating(final Pack pack) {
        final Pack.ResourcesSupplier resources = new Pack.ResourcesSupplier() {
            @Override
            public PackMetadataResources openMetadata(final PackLocationInfo location) {
                return pack.openMetadata();
            }

            @Override
            public Stream<PackResources> openResources(final PackLocationInfo location, final Pack.Metadata metadata) {
                return pack.open().map(MigratingResources::new);
            }
        };
        final Pack.Metadata metadata = new Pack.Metadata(pack.getDescription(), pack.getCompatibility(), pack.getRequestedFeatures(),
                List.of(), pack.isHidden());
        return new Pack(pack.location(), resources, metadata, pack.selectionConfig());
    }

    private static IoSupplier<InputStream> migrated(final Identifier id, final IoSupplier<InputStream> supplier) {
        if (!id.getPath().endsWith(".json")) {
            return supplier;
        }
        final String path = "data/" + id.getNamespace() + "/" + id.getPath();
        return () -> {
            final byte[] bytes;
            try (InputStream in = supplier.get()) {
                bytes = in.readAllBytes();
            }
            return new ByteArrayInputStream(LegacyDataFiles.migrate(path, bytes));
        };
    }

    private record MigratingResources(PackResources delegate) implements PackResources {
        @Override
        public @Nullable IoSupplier<InputStream> getResource(final PackType type, final Identifier id) {
            final IoSupplier<InputStream> found = this.delegate.getResource(type, id);
            return found == null || type != PackType.SERVER_DATA ? found : migrated(id, found);
        }

        @Override
        public void listResources(final PackType type, final String namespace, final String directory, final ResourceOutput output) {
            this.delegate.listResources(type, namespace, directory,
                    type != PackType.SERVER_DATA ? output : (id, supplier) -> output.accept(id, migrated(id, supplier)));
        }

        @Override
        public Set<String> getNamespaces(final PackType type) {
            return this.delegate.getNamespaces(type);
        }

        @Override
        public String packId() {
            return this.delegate.packId();
        }

        @Override
        public Optional<KnownPack> knownPackInfo() {
            return this.delegate.knownPackInfo();
        }

        @Override
        public PackLocationInfo location() {
            return this.delegate.location();
        }

        @Override
        public @Nullable IoSupplier<InputStream> getRootResource(final String... path) {
            return this.delegate.getRootResource(path);
        }

        @Override
        public <T> @Nullable T getMetadataSection(final MetadataSectionType<T> type) throws IOException {
            return this.delegate.getMetadataSection(type);
        }

        @Override
        public boolean isHidden() {
            return this.delegate.isHidden();
        }

        @Override
        public Collection<PackResources> getChildren() {
            final Collection<PackResources> children = this.delegate.getChildren();
            return children == null ? null : children.stream().<PackResources>map(MigratingResources::new).toList();
        }

        @Override
        public void close() {
            this.delegate.close();
        }
    }
}
