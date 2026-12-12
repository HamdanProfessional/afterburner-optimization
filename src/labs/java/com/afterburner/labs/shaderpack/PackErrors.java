package com.afterburner.labs.shaderpack;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class PackErrors {
	public record Error(@Nullable String program, @Nullable String file, int line, String message) {
		@Override
		public String toString() {
			StringBuilder b = new StringBuilder();
			if (this.program != null) b.append(this.program).append(": ");
			if (this.file != null) b.append(this.file).append(this.line > 0 ? ":" + this.line : "").append(": ");
			return b.append(this.message).toString();
		}
	}

	private static final int MAX = 200;
	private static final List<Error> ERRORS = new ArrayList<>();

	private PackErrors() {}

	public static synchronized void clear() {
		ERRORS.clear();
	}

	public static synchronized void report(@Nullable String program, @Nullable String file, int line, String message) {
		if (ERRORS.size() < MAX) ERRORS.add(new Error(program, file, line, message));
	}

	public static synchronized void forgetProgram(String program) {
		ERRORS.removeIf(e -> program.equals(e.program()));
	}

	public static synchronized List<Error> list() {
		return List.copyOf(ERRORS);
	}
}
