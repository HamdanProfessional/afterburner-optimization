package com.afterburner.loader.modrinth;

import com.afterburner.loader.AfterburnerLoader;
import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import net.minecraftforge.fml.ModList;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ModrinthApi {
    private static final String BASE = "https://api.modrinth.com/v2/";
    public static final String LOADER = "forge";
    public static final String DATAPACK_LOADER = "datapack";
    public static final List<String> CATEGORIES = List.of("adventure", "cursed", "decoration", "economy", "equipment",
            "food", "game-mechanics", "library", "magic", "management", "minigame", "mobs", "optimization", "social",
            "storage", "technology", "transportation", "utility", "worldgen");
    private static final long MAX_FILE = 256L * 1024 * 1024;
    private static final Gson GSON = new GsonBuilder()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .create();

    public record SearchHit(String projectId, String slug, String title, @Nullable String description, long downloads,
                            @Nullable String author, @Nullable String clientSide, @Nullable String serverSide,
                            @Nullable String projectType, @Nullable List<String> categories,
                            @Nullable List<String> displayCategories, long follows) {
        public boolean isDatapack() {
            return DATAPACK_LOADER.equals(projectType) || (categories != null && categories.contains(DATAPACK_LOADER));
        }

        public boolean isMod() {
            return "mod".equals(projectType) && (!isDatapack() || categories == null || categories.contains(LOADER));
        }

        public List<String> topics() {
            final List<String> all = displayCategories != null ? displayCategories : categories != null ? categories : List.of();
            return all.stream().filter(CATEGORIES::contains).toList();
        }
    }

    public enum Type { ALL, MODS, DATAPACKS }

    public enum Sort {
        RELEVANCE("relevance"), DOWNLOADS("downloads"), FOLLOWS("follows"), NEWEST("newest"), UPDATED("updated");

        final String index;

        Sort(final String index) {
            this.index = index;
        }
    }

    public enum Side { ANY, CLIENT, SERVER }

    public record Filters(Type type, @Nullable String category, Sort sort, Side side) {
        public static final Filters DEFAULT = new Filters(Type.ALL, null, Sort.RELEVANCE, Side.ANY);

        public Filters withType(final Type value) {
            return new Filters(value, category, sort, side);
        }

        public Filters withCategory(final @Nullable String value) {
            return new Filters(type, value, sort, side);
        }

        public Filters withSort(final Sort value) {
            return new Filters(type, category, value, side);
        }

        public Filters withSide(final Side value) {
            return new Filters(type, category, sort, value);
        }
    }

    public record SearchPage(List<SearchHit> hits, int offset, int totalHits) {}

    public record Project(String id, String slug, String title, String projectType, @Nullable String clientSide,
                          @Nullable String serverSide) {}

    public record VersionFile(String url, String filename, boolean primary, long size, @Nullable Map<String, String> hashes) {}

    public record Dependency(@Nullable String versionId, @Nullable String projectId, @Nullable String fileName,
                             String dependencyType) {}

    public record Version(String id, String projectId, @Nullable String name, String versionNumber,
                          @Nullable String versionType, @Nullable List<String> loaders,
                          @Nullable List<String> gameVersions, @Nullable String datePublished,
                          @Nullable List<VersionFile> files, @Nullable List<Dependency> dependencies) {
        public List<VersionFile> fileList() {
            return files == null ? List.of() : files;
        }

        public List<Dependency> dependencyList() {
            return dependencies == null ? List.of() : dependencies;
        }

        public @Nullable VersionFile mainFile() {
            final String type = isDatapack() ? ".zip" : ".jar";
            VersionFile jar = null;
            for (final VersionFile file : fileList()) {
                if (file.primary()) {
                    return file;
                }
                if (jar == null && file.filename() != null && file.filename().toLowerCase(Locale.ROOT).endsWith(type)) {
                    jar = file;
                }
            }
            return jar;
        }

        public boolean isDatapack() {
            return loaders != null && loaders.contains(DATAPACK_LOADER) && !loaders.contains(LOADER);
        }
    }

    public static final class ModrinthException extends IOException {
        public ModrinthException(final String message) {
            super(message);
        }
    }

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final String userAgent = "afterburner-loader/" + ModList.getModContainerById(AfterburnerLoader.MODID)
            .map(container -> container.getModInfo().getVersion().toString()).orElse("dev") + " (Minecraft Forge mod)";

    public List<SearchHit> search(final String query, final String gameVersion, final int limit) throws IOException {
        final JsonArray facets = new JsonArray();
        facets.add(facet("categories:" + LOADER));
        facets.add(facet("versions:" + gameVersion));
        facets.add(facet("project_type:mod"));
        final JsonObject result = get("search?query=" + encode(query) + "&limit=" + limit
                + (query.isBlank() ? "&index=downloads" : "") + "&facets=" + encode(facets.toString()))
                .getAsJsonObject();
        return GSON.fromJson(result.get("hits"), new TypeToken<List<SearchHit>>() {}.getType());
    }

    public SearchPage search(final String query, final String gameVersion, final int offset, final int limit,
                             final Filters filters) throws IOException {
        final JsonArray facets = new JsonArray();
        switch (filters.type()) {
            case MODS -> {
                facets.add(facet("project_type:mod"));
                facets.add(facet("categories:" + LOADER));
                facets.add(facet("categories!=" + DATAPACK_LOADER));
            }
            case DATAPACKS -> {
                facets.add(facet("project_type:datapack"));
                facets.add(facet("categories:" + LOADER, "categories:" + DATAPACK_LOADER));
            }
            case ALL -> {
                facets.add(facet("project_type:mod", "project_type:datapack"));
                facets.add(facet("categories:" + LOADER, "categories:" + DATAPACK_LOADER));
            }
        }
        facets.add(facet("versions:" + gameVersion));
        if (filters.category() != null) {
            facets.add(facet("categories:" + filters.category()));
        }
        switch (filters.side()) {
            case CLIENT -> facets.add(facet("client_side:required", "client_side:optional"));
            case SERVER -> facets.add(facet("server_side:required", "server_side:optional"));
            case ANY -> { }
        }
        final Sort sort = filters.sort() == Sort.RELEVANCE && query.isBlank() ? Sort.DOWNLOADS : filters.sort();
        final JsonObject result = get("search?query=" + encode(query) + "&offset=" + Math.max(0, offset) + "&limit=" + limit
                + "&index=" + sort.index + "&facets=" + encode(facets.toString())).getAsJsonObject();
        final List<SearchHit> hits = GSON.fromJson(result.get("hits"), new TypeToken<List<SearchHit>>() {}.getType());
        final int total = result.has("total_hits") ? result.get("total_hits").getAsInt() : offset + hits.size();
        return new SearchPage(hits, offset, total);
    }

    public @Nullable Project project(final String idOrSlug) throws IOException {
        final JsonElement json = getOrNull("project/" + encode(idOrSlug));
        return json == null ? null : GSON.fromJson(json, Project.class);
    }

    public List<Project> projects(final Collection<String> ids) throws IOException {
        if (ids.isEmpty()) {
            return List.of();
        }
        final JsonArray array = new JsonArray();
        ids.forEach(array::add);
        return GSON.fromJson(get("projects?ids=" + encode(array.toString())), new TypeToken<List<Project>>() {}.getType());
    }

    public List<Version> versions(final String idOrSlug, final String gameVersion) throws IOException {
        return versions(idOrSlug, gameVersion, LOADER);
    }

    public List<Version> versions(final String idOrSlug, final String gameVersion, final String loader) throws IOException {
        final JsonElement json = getOrNull("project/" + encode(idOrSlug) + "/version?loaders=" + encode("[\"" + loader + "\"]")
                + "&game_versions=" + encode("[\"" + gameVersion + "\"]"));
        if (json == null) {
            return List.of();
        }
        final List<Version> versions = new java.util.ArrayList<>(
                GSON.<List<Version>>fromJson(json, new TypeToken<List<Version>>() {}.getType()));
        versions.sort(java.util.Comparator.comparing((Version v) -> v.datePublished() == null ? "" : v.datePublished()).reversed());
        return versions;
    }

    public @Nullable Version version(final String id) throws IOException {
        final JsonElement json = getOrNull("version/" + encode(id));
        return json == null ? null : GSON.fromJson(json, Version.class);
    }

    public Map<String, Version> versionsByHash(final Collection<String> sha1s) throws IOException {
        if (sha1s.isEmpty()) {
            return Map.of();
        }
        final JsonObject body = new JsonObject();
        final JsonArray hashes = new JsonArray();
        sha1s.forEach(hashes::add);
        body.add("hashes", hashes);
        body.addProperty("algorithm", "sha1");
        return GSON.fromJson(post("version_files", body), new TypeToken<Map<String, Version>>() {}.getType());
    }

    public Map<String, Version> latestByHash(final Collection<String> sha1s, final String gameVersion,
                                             final boolean releasesOnly) throws IOException {
        return latestByHash(sha1s, gameVersion, releasesOnly, LOADER);
    }

    public Map<String, Version> latestByHash(final Collection<String> sha1s, final String gameVersion,
                                             final boolean releasesOnly, final String loader) throws IOException {
        if (sha1s.isEmpty()) {
            return Map.of();
        }
        final JsonObject body = new JsonObject();
        final JsonArray hashes = new JsonArray();
        sha1s.forEach(hashes::add);
        body.add("hashes", hashes);
        body.addProperty("algorithm", "sha1");
        final JsonArray loaders = new JsonArray();
        loaders.add(loader);
        body.add("loaders", loaders);
        final JsonArray games = new JsonArray();
        games.add(gameVersion);
        body.add("game_versions", games);
        if (releasesOnly) {
            final JsonArray types = new JsonArray();
            types.add("release");
            types.add("beta");
            body.add("version_types", types);
        }
        return GSON.fromJson(post("version_files/update", body), new TypeToken<Map<String, Version>>() {}.getType());
    }

    public void download(final VersionFile file, final Path target) throws IOException {
        final URI uri = URI.create(file.url());
        final String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!"https".equals(uri.getScheme()) || !(host.equals("modrinth.com") || host.endsWith(".modrinth.com"))) {
            throw new ModrinthException("Refusing to download " + file.filename() + " from " + host + ": not a Modrinth host");
        }
        if (file.size() > MAX_FILE) {
            throw new ModrinthException(file.filename() + " is " + file.size() / (1024 * 1024) + " MB, more than the "
                    + MAX_FILE / (1024 * 1024) + " MB allowed");
        }
        final Map<String, String> hashes = file.hashes() == null ? Map.of() : file.hashes();
        final String algorithm = hashes.containsKey("sha512") ? "SHA-512" : hashes.containsKey("sha1") ? "SHA-1" : null;
        if (algorithm == null) {
            throw new ModrinthException("Modrinth lists no hash for " + file.filename() + ", so it cannot be checked");
        }
        final String expected = hashes.get(algorithm.equals("SHA-512") ? "sha512" : "sha1");
        final HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(5))
                .header("User-Agent", userAgent).GET().build();
        final HttpResponse<InputStream> response = send(request, HttpResponse.BodyHandlers.ofInputStream());
        final MessageDigest digest = digest(algorithm);
        long size = 0;
        try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(target)) {
            if (response.statusCode() != 200) {
                throw new ModrinthException("Download of " + file.filename() + " failed (HTTP " + response.statusCode() + ")");
            }
            final byte[] buffer = new byte[64 * 1024];
            for (int read; (read = in.read(buffer)) >= 0; ) {
                size += read;
                if (size > MAX_FILE) {
                    throw new ModrinthException(file.filename() + " is larger than Modrinth said");
                }
                digest.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
        } catch (final IOException e) {
            Files.deleteIfExists(target);
            throw e;
        }
        final String actual = HexFormat.of().formatHex(digest.digest());
        if (!actual.equalsIgnoreCase(expected) || (file.size() > 0 && size != file.size())) {
            Files.deleteIfExists(target);
            throw new ModrinthException("The download of " + file.filename() + " does not match the hash Modrinth lists for it");
        }
    }

    public static String sha1(final Path file) throws IOException {
        final MessageDigest digest = digest("SHA-1");
        try (InputStream in = Files.newInputStream(file)) {
            final byte[] buffer = new byte[64 * 1024];
            for (int read; (read = in.read(buffer)) >= 0; ) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static JsonArray facet(final String... values) {
        final JsonArray facet = new JsonArray();
        for (final String value : values) {
            facet.add(value);
        }
        return facet;
    }

    private static String encode(final String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static MessageDigest digest(final String algorithm) {
        try {
            return MessageDigest.getInstance(algorithm);
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonElement get(final String path) throws IOException {
        final JsonElement json = getOrNull(path);
        if (json == null) {
            throw new ModrinthException("Modrinth has nothing at " + path);
        }
        return json;
    }

    private @Nullable JsonElement getOrNull(final String path) throws IOException {
        return request(HttpRequest.newBuilder(URI.create(BASE + path)).GET());
    }

    private JsonElement post(final String path, final JsonObject body) throws IOException {
        final JsonElement json = request(HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())));
        if (json == null) {
            throw new ModrinthException("Modrinth has nothing at " + path);
        }
        return json;
    }

    private @Nullable JsonElement request(final HttpRequest.Builder builder) throws IOException {
        final HttpRequest request = builder.timeout(Duration.ofSeconds(30)).header("User-Agent", userAgent)
                .header("Accept", "application/json").build();
        final HttpResponse<String> response = send(request, HttpResponse.BodyHandlers.ofString());
        final int status = response.statusCode();
        if (status == 404) {
            return null;
        }
        if (status == 429) {
            throw new ModrinthException("Modrinth is rate limiting requests; try again in a minute");
        }
        if (status < 200 || status >= 300) {
            String reason = "HTTP " + status;
            try {
                final JsonObject error = JsonParser.parseString(response.body()).getAsJsonObject();
                if (error.has("description")) {
                    reason = error.get("description").getAsString();
                }
            } catch (final RuntimeException ignored) {
            }
            throw new ModrinthException("Modrinth refused the request: " + reason);
        }
        return JsonParser.parseString(response.body());
    }

    private <T> HttpResponse<T> send(final HttpRequest request, final HttpResponse.BodyHandler<T> handler) throws IOException {
        try {
            return http.send(request, handler);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModrinthException("Interrupted while talking to Modrinth");
        } catch (final java.net.ConnectException | java.net.http.HttpTimeoutException e) {
            throw new ModrinthException("Could not reach Modrinth (" + e.getClass().getSimpleName() + ")");
        }
    }
}
