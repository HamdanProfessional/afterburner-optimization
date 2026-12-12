package com.afterburner.saves;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;

public final class SaveSkip {
	public static final class Memo {
		private String text;
		private long size;
		private FileTime modified;
		public int skipped;
	}

	private SaveSkip() {
	}

	public static java.io.BufferedWriter deferred(Path file, Memo memo) {
		return new java.io.BufferedWriter(new java.io.Writer() {
			private final StringWriter text = new StringWriter();

			@Override
			public void write(char[] buffer, int offset, int length) {
				text.write(buffer, offset, length);
			}

			@Override
			public void flush() {
			}

			@Override
			public void close() throws IOException {
				SaveSkip.write(file, text.toString(), memo);
			}
		});
	}

	public static boolean write(Path file, String text, Memo memo) throws IOException {
		if (memo.text != null && memo.text.equals(text)) {
			try {
				BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
				if (attributes.isRegularFile() && attributes.size() == memo.size && attributes.lastModifiedTime().equals(memo.modified)) {
					memo.skipped++;
					return false;
				}
			} catch (IOException gone) {
			}
		}
		Path parent = file.getParent();
		if (parent != null) net.minecraft.util.FileUtil.createDirectoriesSafe(parent);
		memo.text = null;
		try (java.io.Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
			writer.write(text);
		}
		BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
		memo.size = attributes.size();
		memo.modified = attributes.lastModifiedTime();
		memo.text = text;
		return true;
	}
}
