package com.afterburner.labs.shaderpack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class GlslPreprocessor {
	public enum Mode { GLSL, PROPERTIES }

	public interface FileSource {
		@Nullable String read(String path) throws IOException;
	}

	public static final class Macro {
		final String name;
		final @Nullable List<String> params;
		final boolean variadic;
		final List<Token> body;

		Macro(String name, @Nullable List<String> params, boolean variadic, List<Token> body) {
			this.name = name;
			this.params = params;
			this.variadic = variadic;
			this.body = body;
		}

		public String body() {
			return join(this.body).trim();
		}
	}

	public record Comment(int line, String text) {}

	public record Extension(String name, String behavior) {}

	public static final class Result {
		public final @Nullable String root;
		public final List<String> lines;
		public final List<String> origins;
		public final List<Comment> comments;
		public final @Nullable String version;
		public final List<Extension> extensions;
		public final Map<String, Macro> macros;
		public final List<String> warnings;

		Result(@Nullable String root, List<String> lines, List<String> origins, List<Comment> comments, @Nullable String version,
				List<Extension> extensions, Map<String, Macro> macros, List<String> warnings) {
			this.root = root;
			this.lines = lines;
			this.origins = origins;
			this.comments = comments;
			this.version = version;
			this.extensions = extensions;
			this.macros = macros;
			this.warnings = warnings;
		}

		public String text() {
			StringBuilder out = new StringBuilder();
			for (String line : this.lines) out.append(line).append('\n');
			return out.toString();
		}
	}

	public static final class PreprocessException extends Exception {
		private final @Nullable String file;
		private final int line;

		public PreprocessException(String message) {
			this(message, null, 0);
		}

		public PreprocessException(String message, @Nullable String file, int line) {
			super(message);
			this.file = file;
			this.line = line;
		}

		public @Nullable String file() {
			return this.file;
		}

		public int line() {
			return this.line;
		}
	}

	private static final int MAX_INCLUDE_DEPTH = 64;
	private static final int MAX_INCLUDES = 5000;
	private static final long MAX_INPUT_LINES = 5_000_000;
	private static final int MAX_OUTPUT_LINES = 2_000_000;
	private static final long MAX_EXPANSION_WORK = 2_000_000;
	private static final int MAX_PENDING_LINES = 256;
	private static final int MAX_PENDING_CHARS = 64 * 1024;

	private final FileSource files;
	private final Mode mode;
	private final Map<String, Macro> macros = new HashMap<>();
	private final List<String> lines = new ArrayList<>();
	private final List<String> origins = new ArrayList<>();
	private final List<Comment> comments = new ArrayList<>();
	private final List<Extension> extensions = new ArrayList<>();
	private final List<String> warnings = new ArrayList<>();
	private final List<Cond> conds = new ArrayList<>();
	private @Nullable String version;
	private String file = "";
	private int lineNo;
	private int condBase;
	private int includeCount;
	private long inputLines;
	private long expansionWork;

	public GlslPreprocessor(FileSource files, Mode mode) {
		this.files = files;
		this.mode = mode;
	}

	public void define(String name, String value) {
		this.macros.put(name, new Macro(name, null, false, tokenize(value)));
	}

	public void defineAll(Map<String, Macro> macros) {
		this.macros.putAll(macros);
	}

	public boolean isDefined(String name) {
		return this.macros.containsKey(name);
	}

	public Result process(String path) throws PreprocessException {
		String text;
		try {
			text = this.files.read(path);
		} catch (IOException e) {
			throw this.failed(new PreprocessException("Can't read " + path + ": " + e, path, 0), path);
		}
		if (text == null) throw this.failed(new PreprocessException("Missing file " + path, path, 0), path);
		return this.processText(path, text);
	}

	public Result processText(String path, String text) throws PreprocessException {
		try {
			this.runFile(path, text, 0);
		} catch (PreprocessException e) {
			throw this.failed(e, path);
		}
		return new Result(path, this.lines, this.origins, this.comments, this.version, this.extensions, this.macros, this.warnings);
	}

	private record Cond(boolean parentActive, boolean active, boolean taken, boolean sawElse) {}

	private boolean active() {
		return this.conds.isEmpty() || this.conds.get(this.conds.size() - 1).active;
	}

	private void runFile(String path, String text, int depth) throws PreprocessException {
		if (depth > MAX_INCLUDE_DEPTH) throw new PreprocessException("Includes nested too deep at " + path);
		String outerFile = this.file;
		int outerLine = this.lineNo;
		int condDepth = this.conds.size();
		int outerBase = this.condBase;
		this.condBase = condDepth;
		this.file = path;

		List<String> raw = splitLines(text);
		boolean inBlockComment = false;
		StringBuilder pending = null;
		String pendingOrigin = null;
		int pendingLines = 0;
		for (int i = 0; i < raw.size(); i++) {
			this.lineNo = i + 1;
			if (++this.inputLines > MAX_INPUT_LINES) throw this.error("Too many lines in total (includes inside includes?)");
			String line = raw.get(i);
			while (raw.get(i).endsWith("\\") && i + 1 < raw.size()) {
				line = line.substring(0, line.length() - 1) + raw.get(++i);
			}

			String code;
			List<String> lineComments = new ArrayList<>();
			if (this.mode == Mode.GLSL) {
				StringBuilder codeOut = new StringBuilder();
				inBlockComment = stripComments(line, inBlockComment, codeOut, lineComments);
				code = codeOut.toString();
			} else {
				code = line;
			}

			String trimmed = code.strip();
			if (trimmed.startsWith("#")) {
				if (pending != null) throw this.error("Directive inside a macro call");
				boolean wasActive = this.active();
				this.directive(trimmed.substring(1).strip(), depth);
				if (wasActive) this.addComments(lineComments);
				continue;
			}
			if (!this.active()) continue;
			this.addComments(lineComments);
			if (this.mode == Mode.PROPERTIES) {
				this.emit(code, path + ":" + this.lineNo);
				continue;
			}
			if (trimmed.isEmpty() && pending == null) continue;

			String origin = pending != null ? pendingOrigin : path + ":" + this.lineNo;
			String source = pending != null ? pending.append(' ').append(code).toString() : code;
			this.expansionWork = 0;
			try {
				String expanded = join(this.expand(tokenize(source), Set.of(), false));
				pending = null;
				pendingLines = 0;
				if (!expanded.isBlank()) this.emit(expanded, origin);
			} catch (Incomplete e) {
				pending = new StringBuilder(source);
				pendingOrigin = origin;
				if (++pendingLines > MAX_PENDING_LINES || pending.length() > MAX_PENDING_CHARS) throw this.error("Macro call isn't closed after " + pendingLines + " lines");
			}
		}
		if (pending != null) {
			this.expansionWork = 0;
			this.emit(join(this.expand(tokenize(pending.toString()), Set.of(), true)), pendingOrigin);
		}
		if (this.conds.size() != condDepth) throw this.error("#if without #endif");
		this.condBase = outerBase;
		this.file = outerFile;
		this.lineNo = outerLine;
	}

	private void emit(String line, String origin) throws PreprocessException {
		if (this.lines.size() >= MAX_OUTPUT_LINES) throw this.error("Output is too long");
		this.lines.add(line);
		this.origins.add(origin);
	}

	private void addComments(List<String> lineComments) {
		for (String comment : lineComments) this.comments.add(new Comment(this.lines.size(), comment));
	}

	private static List<String> splitLines(String text) {
		List<String> out = new ArrayList<>();
		int start = 0;
		int n = text.length();
		for (int i = 0; i < n; i++) {
			char c = text.charAt(i);
			if (c == '\n' || c == '\r') {
				out.add(text.substring(start, i));
				if (c == '\r' && i + 1 < n && text.charAt(i + 1) == '\n') i++;
				start = i + 1;
			}
		}
		if (start < n) out.add(text.substring(start));
		return out;
	}

	private static boolean stripComments(String line, boolean inBlock, StringBuilder code, List<String> comments) {
		int n = line.length();
		int i = 0;
		boolean directive = !inBlock && line.stripLeading().startsWith("#");
		StringBuilder comment = inBlock ? new StringBuilder() : null;
		while (i < n) {
			char c = line.charAt(i);
			if (comment != null) {
				if (c == '*' && i + 1 < n && line.charAt(i + 1) == '/') {
					comments.add(comment.toString());
					comment = null;
					code.append(' ');
					i += 2;
				} else {
					comment.append(c);
					i++;
				}
				continue;
			}
			if (directive && c == '"') {
				int end = line.indexOf('"', i + 1);
				if (end < 0) end = n - 1;
				code.append(line, i, end + 1);
				i = end + 1;
				continue;
			}
			if (c == '/' && i + 1 < n) {
				char d = line.charAt(i + 1);
				if (d == '/') {
					comments.add(line.substring(i + 2));
					code.append(' ');
					return false;
				}
				if (d == '*') {
					comment = new StringBuilder();
					i += 2;
					continue;
				}
			}
			code.append(c);
			i++;
		}
		if (comment != null) {
			comments.add(comment.toString());
			return true;
		}
		return false;
	}

	private void directive(String text, int depth) throws PreprocessException {
		int nameEnd = 0;
		while (nameEnd < text.length() && Character.isLetter(text.charAt(nameEnd))) nameEnd++;
		String name = text.substring(0, nameEnd);
		String rest = text.substring(nameEnd).strip();
		boolean active = this.active();

		switch (name) {
			case "if", "ifdef", "ifndef" -> {
				boolean value = false;
				if (active) {
					value = switch (name) {
						case "ifdef" -> this.macros.containsKey(firstIdentifier(rest));
						case "ifndef" -> !this.macros.containsKey(firstIdentifier(rest));
						default -> this.evaluate(rest);
					};
				}
				this.conds.add(new Cond(active, active && value, active && value, false));
			}
			case "elif" -> {
				Cond top = this.top("#elif");
				if (top.sawElse) throw this.error("#elif after #else");
				boolean value = top.parentActive && !top.taken && this.evaluate(rest);
				this.conds.set(this.conds.size() - 1, new Cond(top.parentActive, value, top.taken || value, false));
			}
			case "else" -> {
				Cond top = this.top("#else");
				if (top.sawElse) throw this.error("Second #else");
				boolean value = top.parentActive && !top.taken;
				this.conds.set(this.conds.size() - 1, new Cond(top.parentActive, value, true, true));
			}
			case "endif" -> {
				if (this.conds.size() <= this.condBase) {
					this.warnings.add(this.where() + ": #endif without #if, left out");
					return;
				}
				this.conds.remove(this.conds.size() - 1);
			}
			default -> {
				if (!active) return;
				switch (name) {
					case "define" -> this.defineDirective(rest);
					case "undef" -> this.macros.remove(firstIdentifier(rest));
					case "include" -> this.include(rest, depth);
					case "version" -> {
						if (this.mode == Mode.GLSL && this.version == null) {
							this.version = rest;
							String number = firstNumber(rest);
							if (number != null) this.define("__VERSION__", number);
						}
					}
					case "extension" -> {
						if (this.mode == Mode.GLSL) {
							int colon = rest.indexOf(':');
							String ext = (colon < 0 ? rest : rest.substring(0, colon)).strip();
							this.extensions.add(new Extension(ext, colon < 0 ? "enable" : rest.substring(colon + 1).strip()));
						}
					}
					case "error" -> {
						if (this.mode == Mode.GLSL) throw this.error("#error " + rest);
					}
					case "pragma", "line", "" -> {
					}
					default -> {
						if (this.mode == Mode.GLSL) this.warnings.add(this.where() + ": unknown directive #" + name);
					}
				}
			}
		}
	}

	private Cond top(String directive) throws PreprocessException {
		if (this.conds.size() <= this.condBase) throw this.error(directive + " without #if");
		return this.conds.get(this.conds.size() - 1);
	}

	private void defineDirective(String rest) throws PreprocessException {
		int i = 0;
		int n = rest.length();
		while (i < n && isIdentPart(rest.charAt(i))) i++;
		if (i == 0) throw this.error("#define without a name");
		String name = rest.substring(0, i);
		List<String> params = null;
		boolean variadic = false;
		if (i < n && rest.charAt(i) == '(') {
			int close = rest.indexOf(')', i);
			if (close < 0) throw this.error("Unclosed parameter list for " + name);
			params = new ArrayList<>();
			for (String param : rest.substring(i + 1, close).split(",")) {
				String p = param.strip();
				if (p.isEmpty()) continue;
				if (p.equals("...")) {
					variadic = true;
					p = "__VA_ARGS__";
				}
				params.add(p);
			}
			i = close + 1;
		}
		this.macros.put(name, new Macro(name, params, variadic, tokenize(rest.substring(i).strip())));
	}

	private void include(String rest, int depth) throws PreprocessException {
		String target;
		if (rest.startsWith("\"") && rest.indexOf('"', 1) > 0) {
			target = rest.substring(1, rest.indexOf('"', 1));
		} else if (rest.startsWith("<") && rest.indexOf('>') > 0) {
			target = rest.substring(1, rest.indexOf('>'));
		} else {
			throw this.error("Bad #include " + rest);
		}
		String path = PackFiles.resolve(this.file, target);
		if (path == null) throw this.error("Include outside the pack: " + target);
		String text;
		try {
			text = this.files.read(path);
		} catch (IOException e) {
			throw this.error("Can't read " + path + ": " + e);
		}
		if (text == null) throw this.error("Missing include " + path);
		if (++this.includeCount > MAX_INCLUDES) throw this.error("Too many includes in one run (a file including itself?)");
		this.runFile(path, text, depth + 1);
	}

	private String where() {
		return this.file + ":" + this.lineNo;
	}

	private PreprocessException error(String message) {
		return new PreprocessException(this.where() + ": " + message, this.file, this.lineNo);
	}

	private PreprocessException failed(PreprocessException e, String root) {
		PreprocessException placed = e;
		if (e.file() == null) {
			placed = GlslTranslator.V2 ? new PreprocessException(this.where() + ": " + e.getMessage(), this.file, this.lineNo) : e;
			placed.setStackTrace(e.getStackTrace());
		}
		if (GlslTranslator.V2) {
			String detail = placed.getMessage();
			String prefix = placed.file() + ":" + placed.line() + ": ";
			if (placed.file() != null && detail.startsWith(prefix)) detail = detail.substring(prefix.length());
			boolean glsl = this.mode == Mode.GLSL;
			PackErrors.report(glsl ? GlslTranslator.programOf(root) : null, placed.file() != null ? placed.file() : root, placed.line(), detail);
		}
		return placed;
	}

	private static String firstIdentifier(String text) {
		int i = 0;
		while (i < text.length() && !isIdentStart(text.charAt(i))) i++;
		int start = i;
		while (i < text.length() && isIdentPart(text.charAt(i))) i++;
		return text.substring(start, i);
	}

	private static @Nullable String firstNumber(String text) {
		int i = 0;
		while (i < text.length() && !Character.isDigit(text.charAt(i))) i++;
		int start = i;
		while (i < text.length() && Character.isDigit(text.charAt(i))) i++;
		return start == i ? null : text.substring(start, i);
	}

	enum Kind { IDENT, NUMBER, SPACE, OTHER }

	record Token(Kind kind, String text) {
		boolean is(String s) {
			return this.kind == Kind.OTHER && this.text.equals(s);
		}
	}

	private static final Token SPACE = new Token(Kind.SPACE, " ");

	static boolean isIdentStart(char c) {
		return c == '_' || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
	}

	static boolean isIdentPart(char c) {
		return isIdentStart(c) || (c >= '0' && c <= '9');
	}

	static List<Token> tokenize(String text) {
		List<Token> out = new ArrayList<>();
		int n = text.length();
		int i = 0;
		while (i < n) {
			char c = text.charAt(i);
			int start = i;
			if (isIdentStart(c)) {
				while (i < n && isIdentPart(text.charAt(i))) i++;
				out.add(new Token(Kind.IDENT, text.substring(start, i)));
			} else if (Character.isDigit(c) || (c == '.' && i + 1 < n && Character.isDigit(text.charAt(i + 1)))) {
				i++;
				while (i < n) {
					char d = text.charAt(i);
					if (isIdentPart(d) || d == '.') {
						i++;
					} else if ((d == '+' || d == '-') && (text.charAt(i - 1) == 'e' || text.charAt(i - 1) == 'E') && !isHex(text, start)) {
						i++;
					} else {
						break;
					}
				}
				out.add(new Token(Kind.NUMBER, text.substring(start, i)));
			} else if (Character.isWhitespace(c)) {
				while (i < n && Character.isWhitespace(text.charAt(i))) i++;
				out.add(new Token(Kind.SPACE, text.substring(start, i)));
			} else if (c == '#' && i + 1 < n && text.charAt(i + 1) == '#') {
				i += 2;
				out.add(new Token(Kind.OTHER, "##"));
			} else {
				i++;
				out.add(new Token(Kind.OTHER, String.valueOf(c)));
			}
		}
		return out;
	}

	private static boolean isHex(String text, int start) {
		return start + 1 < text.length() && text.charAt(start) == '0' && (text.charAt(start + 1) == 'x' || text.charAt(start + 1) == 'X');
	}

	static String join(List<Token> tokens) {
		StringBuilder out = new StringBuilder();
		for (Token token : tokens) out.append(token.text);
		return out.toString();
	}

	private static final class Incomplete extends RuntimeException {
		Incomplete() {
			super(null, null, false, false);
		}
	}

	private List<Token> expand(List<Token> tokens, Set<String> hidden, boolean atEnd) throws PreprocessException {
		List<Token> out = new ArrayList<>();
		int n = tokens.size();
		int i = 0;
		while (i < n) {
			this.charge(1);
			Token token = tokens.get(i);
			Macro macro = token.kind == Kind.IDENT && !hidden.contains(token.text) ? this.macros.get(token.text) : null;
			if (macro == null) {
				if (token.kind == Kind.IDENT && token.text.equals("__LINE__")) {
					out.add(new Token(Kind.NUMBER, Integer.toString(this.lineNo)));
				} else if (token.kind == Kind.IDENT && token.text.equals("__FILE__")) {
					out.add(new Token(Kind.NUMBER, "0"));
				} else {
					out.add(token);
				}
				i++;
				continue;
			}
			Set<String> inner = new HashSet<>(hidden);
			inner.add(macro.name);
			if (macro.params == null) {
				List<Token> replaced = this.expand(this.substitute(macro, List.of(), inner), inner, true);
				i++;
				int last = replaced.size() - 1;
				while (last >= 0 && replaced.get(last).kind == Kind.SPACE) last--;
				if (last >= 0 && this.callsNext(replaced.get(last), hidden, tokens, i)) {
					out.addAll(replaced.subList(0, last));
					List<Token> rest = new ArrayList<>();
					rest.add(replaced.get(last));
					rest.addAll(tokens.subList(i, n));
					tokens = rest;
					n = tokens.size();
					i = 0;
				} else {
					out.addAll(replaced);
				}
				continue;
			}
			int j = i + 1;
			while (j < n && tokens.get(j).kind == Kind.SPACE) j++;
			if (j >= n && !atEnd) throw new Incomplete();
			if (j >= n || !tokens.get(j).is("(")) {
				out.add(token);
				i++;
				continue;
			}
			List<List<Token>> args = new ArrayList<>();
			List<Token> arg = new ArrayList<>();
			int parens = 0;
			int k = j + 1;
			for (; k < n; k++) {
				Token t = tokens.get(k);
				if (t.is("(")) {
					parens++;
				} else if (t.is(")")) {
					if (parens == 0) break;
					parens--;
				} else if (t.is(",") && parens == 0 && !(macro.variadic && args.size() == macro.params.size() - 1)) {
					args.add(arg);
					arg = new ArrayList<>();
					continue;
				}
				arg.add(t);
			}
			if (k >= n) {
				if (atEnd) throw this.error("Unclosed call to macro " + macro.name);
				throw new Incomplete();
			}
			args.add(arg);
			if (macro.params.isEmpty() && args.size() == 1 && join(args.get(0)).isBlank()) args.clear();
			if (args.size() != macro.params.size()) {
				throw this.error("Macro " + macro.name + " takes " + macro.params.size() + " arguments, got " + args.size());
			}
			List<Token> replaced = this.expand(this.substitute(macro, args, hidden), inner, true);
			i = k + 1;
			int last = replaced.size() - 1;
			while (last >= 0 && replaced.get(last).kind == Kind.SPACE) last--;
			if (last >= 0 && this.callsNext(replaced.get(last), hidden, tokens, i)) {
				out.addAll(replaced.subList(0, last));
				List<Token> rest = new ArrayList<>();
				rest.add(replaced.get(last));
				rest.addAll(tokens.subList(i, n));
				tokens = rest;
				n = tokens.size();
				i = 0;
			} else {
				out.addAll(replaced);
			}
		}
		return out;
	}

	private void charge(int amount) throws PreprocessException {
		this.expansionWork += amount;
		if (this.expansionWork > MAX_EXPANSION_WORK) throw this.error("Macro expansion is too large");
	}

	private boolean callsNext(Token name, Set<String> hidden, List<Token> tokens, int from) {
		if (name.kind != Kind.IDENT || hidden.contains(name.text)) return false;
		Macro macro = this.macros.get(name.text);
		if (macro == null || macro.params == null) return false;
		for (int j = from; j < tokens.size(); j++) {
			if (tokens.get(j).kind == Kind.SPACE) continue;
			return tokens.get(j).is("(");
		}
		return false;
	}

	private List<Token> substitute(Macro macro, List<List<Token>> args, Set<String> hidden) throws PreprocessException {
		List<Token> body = macro.body;
		List<Token> out = new ArrayList<>();
		this.charge(body.size());
		for (int i = 0; i < body.size(); i++) {
			Token token = body.get(i);
			int param = token.kind == Kind.IDENT && macro.params != null ? macro.params.indexOf(token.text) : -1;
			if (param < 0) {
				out.add(token);
				continue;
			}
			List<Token> arg = trim(args.get(param));
			this.charge(arg.size());
			if (nextTo(body, i, "##")) {
				out.addAll(arg);
			} else {
				out.addAll(this.expand(arg, hidden, true));
			}
		}
		if (out.stream().noneMatch(t -> t.is("##"))) return out;
		List<Token> pasted = new ArrayList<>();
		for (int i = 0; i < out.size(); i++) {
			Token token = out.get(i);
			if (!token.is("##")) {
				pasted.add(token);
				continue;
			}
			while (!pasted.isEmpty() && pasted.get(pasted.size() - 1).kind == Kind.SPACE) pasted.remove(pasted.size() - 1);
			int j = i + 1;
			while (j < out.size() && out.get(j).kind == Kind.SPACE) j++;
			String left = pasted.isEmpty() ? "" : pasted.remove(pasted.size() - 1).text;
			String right = j < out.size() ? out.get(j).text : "";
			pasted.addAll(tokenize(left + right));
			i = j;
		}
		return pasted;
	}

	private static boolean nextTo(List<Token> body, int i, String op) {
		for (int j = i - 1; j >= 0; j--) {
			if (body.get(j).kind == Kind.SPACE) continue;
			if (body.get(j).is(op)) return true;
			break;
		}
		for (int j = i + 1; j < body.size(); j++) {
			if (body.get(j).kind == Kind.SPACE) continue;
			return body.get(j).is(op);
		}
		return false;
	}

	private static List<Token> trim(List<Token> tokens) {
		int start = 0;
		int end = tokens.size();
		while (start < end && tokens.get(start).kind == Kind.SPACE) start++;
		while (end > start && tokens.get(end - 1).kind == Kind.SPACE) end--;
		return tokens.subList(start, end);
	}

	public boolean evaluate(String expression) throws PreprocessException {
		List<Token> tokens = tokenize(expression);
		List<Token> resolved = new ArrayList<>();
		for (int i = 0; i < tokens.size(); i++) {
			Token token = tokens.get(i);
			if (token.kind != Kind.IDENT || !token.text.equals("defined")) {
				resolved.add(token);
				continue;
			}
			int j = i + 1;
			while (j < tokens.size() && tokens.get(j).kind == Kind.SPACE) j++;
			boolean paren = j < tokens.size() && tokens.get(j).is("(");
			if (paren) {
				j++;
				while (j < tokens.size() && tokens.get(j).kind == Kind.SPACE) j++;
			}
			if (j >= tokens.size() || tokens.get(j).kind != Kind.IDENT) throw this.error("Bad 'defined' in #if " + expression);
			boolean defined = this.macros.containsKey(tokens.get(j).text);
			if (paren) {
				j++;
				while (j < tokens.size() && tokens.get(j).kind == Kind.SPACE) j++;
				if (j >= tokens.size() || !tokens.get(j).is(")")) throw this.error("Bad 'defined' in #if " + expression);
			}
			resolved.add(new Token(Kind.NUMBER, defined ? "1" : "0"));
			i = j;
		}
		this.expansionWork = 0;
		List<Token> expanded = this.expand(resolved, Set.of(), true);
		List<Token> clean = new ArrayList<>();
		for (Token token : expanded) if (token.kind != Kind.SPACE) clean.add(token);
		if (clean.isEmpty()) {
			this.warnings.add(this.where() + ": empty #if");
			return false;
		}
		try {
			ExprParser parser = new ExprParser(clean);
			double value = parser.ternary().d;
			if (parser.at < clean.size()) throw new PreprocessException("unexpected '" + clean.get(parser.at).text + "'");
			return value != 0;
		} catch (PreprocessException | RuntimeException e) {
			throw this.error("Can't evaluate #if " + expression + " (" + e.getMessage() + ")");
		}
	}

	private record Num(double d, boolean isFloat) {
		static Num of(double d) {
			return new Num(d, false);
		}
	}

	private static final class ExprParser {
		private static final int MAX_DEPTH = 100;

		private final List<Token> tokens;
		int at;
		private int depth;
		private int skipping;

		ExprParser(List<Token> tokens) {
			this.tokens = tokens;
		}

		private void enter() throws PreprocessException {
			if (++this.depth > MAX_DEPTH) throw new PreprocessException("expression nested too deeply");
		}

		private boolean peek(String op) {
			if (this.at >= this.tokens.size()) return false;
			int len = op.length();
			for (int k = 0; k < len; k++) {
				if (this.at + k >= this.tokens.size() || !this.tokens.get(this.at + k).is(String.valueOf(op.charAt(k)))) return false;
			}
			if (len == 1 && this.at + 1 < this.tokens.size()) {
				String next = this.tokens.get(this.at + 1).text;
				String both = op + next;
				if (this.tokens.get(this.at + 1).kind == Kind.OTHER
						&& (both.equals("<=") || both.equals(">=") || both.equals("==") || both.equals("!=") || both.equals("<<")
						|| both.equals(">>") || both.equals("&&") || both.equals("||"))) {
					return false;
				}
			}
			return true;
		}

		private boolean take(String op) {
			if (!this.peek(op)) return false;
			this.at += op.length();
			return true;
		}

		Num ternary() throws PreprocessException {
			this.enter();
			Num cond = this.binary(0);
			if (this.take("?")) {
				boolean yes = cond.d != 0;
				if (!yes) this.skipping++;
				Num a = this.ternary();
				if (!yes) this.skipping--;
				if (!this.take(":")) throw new PreprocessException("missing ':'");
				if (yes) this.skipping++;
				Num b = this.ternary();
				if (yes) this.skipping--;
				cond = yes ? a : b;
			}
			this.depth--;
			return cond;
		}

		private static final String[][] LEVELS = {
			{"||"}, {"&&"}, {"|"}, {"^"}, {"&"}, {"==", "!="}, {"<=", ">=", "<", ">"}, {"<<", ">>"}, {"+", "-"}, {"*", "/", "%"}
		};

		private Num binary(int level) throws PreprocessException {
			if (level == LEVELS.length) return this.unary();
			Num left = this.binary(level + 1);
			outer:
			while (true) {
				for (String op : LEVELS[level]) {
					if (this.take(op)) {
						boolean skip = (op.equals("||") && left.d != 0) || (op.equals("&&") && left.d == 0);
						if (skip) this.skipping++;
						Num right = this.binary(level + 1);
						if (skip) this.skipping--;
						left = this.apply(op, left, right);
						continue outer;
					}
				}
				return left;
			}
		}

		private Num apply(String op, Num x, Num y) throws PreprocessException {
			double a = x.d;
			double b = y.d;
			boolean ints = !x.isFloat && !y.isFloat;
			boolean f = !ints;
			return switch (op) {
				case "||" -> Num.of((a != 0 || b != 0) ? 1 : 0);
				case "&&" -> Num.of((a != 0 && b != 0) ? 1 : 0);
				case "|" -> Num.of((long) a | (long) b);
				case "^" -> Num.of((long) a ^ (long) b);
				case "&" -> Num.of((long) a & (long) b);
				case "==" -> Num.of(a == b ? 1 : 0);
				case "!=" -> Num.of(a != b ? 1 : 0);
				case "<=" -> Num.of(a <= b ? 1 : 0);
				case ">=" -> Num.of(a >= b ? 1 : 0);
				case "<" -> Num.of(a < b ? 1 : 0);
				case ">" -> Num.of(a > b ? 1 : 0);
				case "<<" -> Num.of((long) a << (long) b);
				case ">>" -> Num.of((long) a >> (long) b);
				case "+" -> new Num(a + b, f);
				case "-" -> new Num(a - b, f);
				case "*" -> new Num(a * b, f);
				case "/" -> {
					if (b == 0) {
						if (this.skipping > 0) yield Num.of(0);
						throw new PreprocessException("division by zero");
					}
					yield ints ? Num.of((double) ((long) a / (long) b)) : new Num(a / b, true);
				}
				case "%" -> {
					if (b == 0) {
						if (this.skipping > 0) yield Num.of(0);
						throw new PreprocessException("division by zero");
					}
					yield ints ? Num.of((double) ((long) a % (long) b)) : new Num(a % b, true);
				}
				default -> throw new PreprocessException("bad operator " + op);
			};
		}

		private Num unary() throws PreprocessException {
			this.enter();
			Num result;
			if (this.take("!")) {
				result = Num.of(this.unary().d == 0 ? 1 : 0);
			} else if (this.take("-")) {
				Num v = this.unary();
				result = new Num(-v.d, v.isFloat);
			} else if (this.take("+")) {
				result = this.unary();
			} else if (this.take("~")) {
				result = Num.of(~(long) this.unary().d);
			} else if (this.take("(")) {
				result = this.ternary();
				if (!this.take(")")) throw new PreprocessException("missing ')'");
			} else {
				if (this.at >= this.tokens.size()) throw new PreprocessException("expression ends early");
				Token token = this.tokens.get(this.at);
				if (token.kind == Kind.OTHER && token.text.length() == 1 && "=<>&|*/%^?:)".contains(token.text)) {
					this.depth--;
					return Num.of(0);
				}
				this.at++;
				if (token.kind == Kind.NUMBER) {
					result = parseNumber(token.text);
				} else if (token.kind == Kind.IDENT) {
					result = Num.of(token.text.equals("true") ? 1 : 0);
				} else {
					throw new PreprocessException("unexpected '" + token.text + "'");
				}
			}
			this.depth--;
			return result;
		}

		static Num parseNumber(String text) throws PreprocessException {
			String t = text;
			try {
				if (t.startsWith("0x") || t.startsWith("0X")) {
					t = t.replaceAll("[uUlL]+$", "");
					return Num.of(Long.parseLong(t.substring(2), 16));
				}
				if (t.matches("[0-9]+[uUlL]*")) {
					t = t.replaceAll("[uUlL]+$", "");
					return Num.of(t.length() > 1 && t.startsWith("0") ? Long.parseLong(t, 8) : Long.parseLong(t));
				}
				return new Num(Double.parseDouble(t.replaceAll("(?i)(lf|f)$", "")), true);
			} catch (NumberFormatException e) {
				throw new PreprocessException("bad number " + text);
			}
		}
	}
}
