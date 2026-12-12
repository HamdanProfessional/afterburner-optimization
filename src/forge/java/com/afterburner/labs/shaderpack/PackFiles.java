package com.afterburner.labs.shaderpack;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Enumeration;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.jspecify.annotations.Nullable;

public final class PackFiles implements Closeable {
	private final String name;
	private final @Nullable ZipFile zip;
	private final String zipRoot;
	private final @Nullable Path dir;
	private @Nullable Rewriter rewriter;

	public interface Rewriter {
		String rewrite(String path, String text);
	}

	private PackFiles(String name, @Nullable ZipFile zip, String zipRoot, @Nullable Path dir) {
		this.name = name;
		this.zip = zip;
		this.zipRoot = zipRoot;
		this.dir = dir;
	}

	public static PackFiles open(Path pack) throws IOException {
		String name = pack.getFileName().toString();
		if (Files.isDirectory(pack)) {
			Path shaders = pack.resolve("shaders");
			if (Files.isDirectory(shaders)) return new PackFiles(name, null, "", shaders);
			if (name.equals("shaders")) return new PackFiles(pack.getParent().getFileName().toString(), null, "", pack);
			throw new IOException("No shaders folder in " + pack);
		}
		ZipFile zip = new ZipFile(pack.toFile(), StandardCharsets.UTF_8);
		String root = null;
		for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) {
			String entry = e.nextElement().getName();
			String candidate;
			if (entry.startsWith("shaders/")) {
				candidate = "shaders/";
			} else {
				int at = entry.indexOf("/shaders/");
				if (at < 0) continue;
				candidate = entry.substring(0, at + "/shaders/".length());
			}
			if (root == null || candidate.length() < root.length()) root = candidate;
		}
		if (root == null) {
			zip.close();
			throw new IOException("No shaders folder in " + pack);
		}
		return new PackFiles(name, zip, root, null);
	}

	public String name() {
		return this.name;
	}

	public void rewriteWith(@Nullable Rewriter rewriter) {
		this.rewriter = rewriter;
	}

	public @Nullable String read(String path) throws IOException {
		String text = this.readRaw(path);
		Rewriter r = this.rewriter;
		return text == null || r == null ? text : r.rewrite(normalize(path), text);
	}

	public @Nullable String readRaw(String path) throws IOException {
		String normal = normalize(path);
		if (normal == null) return null;
		if (this.zip != null) {
			ZipEntry entry = this.zip.getEntry(this.zipRoot + normal.substring(1));
			if (entry == null || entry.isDirectory()) return null;
			try (InputStream in = this.zip.getInputStream(entry)) {
				return new String(readLimited(in, normal), StandardCharsets.UTF_8);
			}
		}
		Path file = this.fileOf(normal);
		if (file == null || !Files.isRegularFile(file)) return null;
		try (InputStream in = Files.newInputStream(file)) {
			return new String(readLimited(in, normal), StandardCharsets.UTF_8);
		}
	}

	public List<String> list() throws IOException {
		List<String> out = new ArrayList<>();
		if (this.zip != null) {
			for (Enumeration<? extends ZipEntry> e = this.zip.entries(); e.hasMoreElements(); ) {
				ZipEntry entry = e.nextElement();
				if (!entry.isDirectory() && entry.getName().startsWith(this.zipRoot)) out.add("/" + entry.getName().substring(this.zipRoot.length()));
			}
		} else {
			try (Stream<Path> files = Files.walk(this.dir)) {
				files.filter(Files::isRegularFile).forEach(f -> out.add("/" + this.dir.relativize(f).toString().replace('\\', '/')));
			}
		}
		out.sort(null);
		return out;
	}

	public byte @Nullable [] readBytes(String path) throws IOException {
		String normal = normalize(path);
		if (normal == null) return null;
		if (this.zip != null) {
			ZipEntry entry = this.zip.getEntry(this.zipRoot + normal.substring(1));
			if (entry == null || entry.isDirectory()) return null;
			try (InputStream in = this.zip.getInputStream(entry)) {
				return readLimited(in, normal);
			}
		}
		Path file = this.fileOf(normal);
		if (file == null || !Files.isRegularFile(file)) return null;
		try (InputStream in = Files.newInputStream(file)) {
			return readLimited(in, normal);
		}
	}

	public boolean exists(String path) {
		String normal = normalize(path);
		if (normal == null) return false;
		if (this.zip != null) {
			ZipEntry entry = this.zip.getEntry(this.zipRoot + normal.substring(1));
			return entry != null && !entry.isDirectory();
		}
		Path file = this.fileOf(normal);
		return file != null && Files.isRegularFile(file);
	}

	private static final int MAX_FILE_BYTES = 16 * 1024 * 1024;

	private static byte[] readLimited(InputStream in, String path) throws IOException {
		byte[] bytes = in.readNBytes(MAX_FILE_BYTES + 1);
		if (bytes.length > MAX_FILE_BYTES) throw new IOException(path + " is larger than " + (MAX_FILE_BYTES >> 20) + " MB");
		return bytes;
	}

	private @Nullable Path fileOf(String normal) {
		Path root = this.dir.toAbsolutePath().normalize();
		Path file = root.resolve(normal.substring(1)).normalize();
		return file.startsWith(root) ? file : null;
	}

	public static @Nullable String resolve(String from, String path) {
		if (path.startsWith("/")) return normalize(path);
		int slash = from.lastIndexOf('/');
		return normalize(from.substring(0, slash + 1) + path);
	}

	static @Nullable String normalize(String path) {
		Deque<String> parts = new ArrayDeque<>();
		for (String part : path.replace('\\', '/').split("/")) {
			if (part.isEmpty() || part.equals(".")) continue;
			if (part.equals("..")) {
				if (parts.isEmpty()) return null;
				parts.removeLast();
			} else {
				if (part.indexOf(':') >= 0) return null;
				parts.addLast(part);
			}
		}
		return "/" + String.join("/", parts);
	}

	@Override
	public void close() throws IOException {
		if (this.zip != null) this.zip.close();
	}
}
