package com.afterburner.labs.shaderpack;

import com.afterburner.labs.shaderpack.GlslPreprocessor.Kind;
import com.afterburner.labs.shaderpack.GlslPreprocessor.Token;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class SamplerTernary {
	static final int MAX_CALL = 4000;
	private static final int MAX_REWRITES = 64;

	private SamplerTernary() {}

	static List<Token> rewrite(List<Token> body, Set<String> opaque, List<String> warnings) {
		if (opaque.isEmpty()) return body;
		boolean any = false;
		for (Token t : body) {
			if (t.is("?")) {
				any = true;
				break;
			}
		}
		if (!any) return body;
		List<Token> tokens = body;
		boolean copied = false;
		int rewrites = 0;
		for (int i = 0; i < tokens.size(); i++) {
			if (!tokens.get(i).is("?")) continue;
			int[] hit = match(tokens, i, opaque);
			if (hit == null) continue;
			if (hit[0] < 0 || rewrites >= MAX_REWRITES || hit[5] - hit[0] > MAX_CALL) {
				warnings.add("A ternary on samplers (" + tokens.get(hit[6]).text() + ", " + tokens.get(hit[7]).text() + ") was left as it is; strict drivers reject it");
				continue;
			}
			if (!copied) {
				tokens = new ArrayList<>(tokens);
				copied = true;
			}
			String cond = text(tokens, hit[2], i).strip();
			String first = call(tokens, hit, tokens.get(hit[6]).text(), false);
			String second = call(tokens, hit, tokens.get(hit[7]).text(), true);
			String text = "((" + cond + ") ? " + first + " : " + second + ")";
			List<Token> replacement = GlslPreprocessor.tokenize(text);
			tokens.subList(hit[0], hit[5] + 1).clear();
			tokens.addAll(hit[0], replacement);
			rewrites++;
			i = hit[0] - 1;
		}
		return tokens;
	}

	private static String text(List<Token> tokens, int from, int to) {
		StringBuilder sb = new StringBuilder();
		for (int k = from; k < to; k++) sb.append(tokens.get(k).text());
		return sb.toString();
	}

	private static String call(List<Token> tokens, int[] hit, String sampler, boolean flat) {
		String s = text(tokens, hit[0], hit[2]) + " " + sampler + " " + text(tokens, hit[4], hit[5] + 1);
		return flat ? s.replace('\n', ' ').replace('\r', ' ') : s;
	}

	private static int next(List<Token> tokens, int from) {
		int k = from;
		while (k < tokens.size() && tokens.get(k).kind() == Kind.SPACE) k++;
		return k;
	}

	private static int prev(List<Token> tokens, int from) {
		int k = from;
		while (k >= 0 && tokens.get(k).kind() == Kind.SPACE) k--;
		return k;
	}

	private static boolean open(Token t) {
		return t.is("(") || t.is("[") || t.is("{");
	}

	private static boolean close(Token t) {
		return t.is(")") || t.is("]") || t.is("}");
	}

	private static int[] match(List<Token> tokens, int q, Set<String> opaque) {
		int n = tokens.size();
		int a = next(tokens, q + 1);
		if (a >= n || tokens.get(a).kind() != Kind.IDENT || !opaque.contains(tokens.get(a).text())) return null;
		int colon = next(tokens, a + 1);
		if (colon >= n || !tokens.get(colon).is(":")) return null;
		int b = next(tokens, colon + 1);
		if (b >= n || tokens.get(b).kind() != Kind.IDENT || !opaque.contains(tokens.get(b).text())) return null;
		int end = next(tokens, b + 1);
		if (end >= n) return null;
		int[] none = {-1, 0, 0, colon, 0, 0, a, b};
		if (!tokens.get(end).is(",") && !tokens.get(end).is(")")) return none;
		int depth = 0;
		int argStart = -1;
		int open = -1;
		for (int k = q - 1; k >= 0; k--) {
			Token t = tokens.get(k);
			if (close(t)) {
				depth++;
			} else if (open(t)) {
				if (depth == 0) {
					if (!t.is("(")) return none;
					open = k;
					if (argStart < 0) argStart = k + 1;
					break;
				}
				depth--;
			} else if (depth == 0 && t.is(",")) {
				if (argStart < 0) argStart = k + 1;
			} else if (depth == 0 && (t.is(";") || t.is("?") || t.is(":"))) {
				return none;
			}
		}
		if (open < 0) return none;
		int name = prev(tokens, open - 1);
		if (name < 0 || tokens.get(name).kind() != Kind.IDENT) return none;
		String id = tokens.get(name).text();
		if (id.equals("if") || id.equals("while") || id.equals("for") || id.equals("switch") || id.equals("return")) return none;
		int d = 0;
		int close = -1;
		for (int k = open; k < n; k++) {
			Token t = tokens.get(k);
			if (open(t)) d++;
			else if (close(t) && --d == 0) {
				close = k;
				break;
			}
		}
		if (close < 0 || end > close) return none;
		return new int[] {name, open, argStart, colon, end, close, a, b};
	}
}
