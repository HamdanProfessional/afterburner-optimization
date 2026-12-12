package com.afterburner.labs.shaderpack;

import com.afterburner.labs.shaderpack.GlslPreprocessor.Kind;
import com.afterburner.labs.shaderpack.GlslPreprocessor.Token;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

final class OpaqueLayer {
	private static final Set<String> SAMPLING = Set.of("texture", "textureGrad", "textureLod");

	private OpaqueLayer() {
	}

	static @Nullable List<Token> strip(List<Token> body) {
		List<Integer> sig = new ArrayList<>();
		for (int i = 0; i < body.size(); i++) if (body.get(i).kind() != Kind.SPACE) sig.add(i);
		int[] found = findAlphaDiscard(body, sig);
		if (found == null) return null;
		List<Token> out = new ArrayList<>(body);
		for (int i = found[0]; i <= found[1]; i++) {
			long breaks = out.get(i).text().chars().filter(c -> c == '\n').count();
			out.set(i, new Token(Kind.SPACE, breaks > 0 ? "\n".repeat((int) breaks) : i == found[0] ? " " : ""));
		}
		return hasEarlyTestHazard(out) ? null : out;
	}

	static boolean hasEarlyTestHazard(List<Token> body) {
		for (Token t : body) {
			if (t.kind() != Kind.IDENT) continue;
			String s = t.text();
			if (s.equals("discard") || s.equals("gl_FragDepth") || s.equals("gl_SampleMask") || s.equals("gl_FragStencilRefARB")) return true;
		}
		return false;
	}

	private static int @Nullable [] findAlphaDiscard(List<Token> body, List<Integer> sig) {
		for (int k = 0; k + 9 < sig.size(); k++) {
			if (!text(body, sig, k).equals("if") || !text(body, sig, k + 1).equals("(")) continue;
			String v = text(body, sig, k + 2);
			if (body.get(sig.get(k + 2)).kind() != Kind.IDENT || !text(body, sig, k + 3).equals(".")) continue;
			String comp = text(body, sig, k + 4);
			if (!comp.equals("a") && !comp.equals("w")) continue;
			int at = k + 5;
			if (!text(body, sig, at).equals("<")) continue;
			boolean orEqual = text(body, sig, at + 1).equals("=");
			if (orEqual) at++;
			at++;
			float limit;
			try {
				limit = Float.parseFloat(text(body, sig, at).replaceAll("[fF]$", ""));
			} catch (NumberFormatException e) {
				continue;
			}
			if (!(orEqual ? limit < 1.0F : limit <= 1.0F)) continue;
			if (!text(body, sig, at + 1).equals(")")) continue;
			int end;
			if (text(body, sig, at + 2).equals("discard") && text(body, sig, at + 3).equals(";")) {
				end = at + 3;
			} else if (text(body, sig, at + 2).equals("{") && text(body, sig, at + 3).equals("discard") && text(body, sig, at + 4).equals(";")
					&& text(body, sig, at + 5).equals("}")) {
				end = at + 5;
			} else {
				continue;
			}
			if (alphaIsAtlasTexel(body, sig, k, v)) return new int[] {sig.get(k), sig.get(end)};
		}
		return null;
	}

	private static boolean alphaIsAtlasTexel(List<Token> body, List<Integer> sig, int k, String v) {
		int depth = 0;
		for (int j = k - 1; j >= 0; j--) {
			String s = text(body, sig, j);
			if (s.equals("}")) {
				depth++;
			} else if (s.equals("{")) {
				if (depth == 0) return false;
				depth--;
			} else if (body.get(sig.get(j)).kind() == Kind.IDENT && s.equals(v)) {
				return depth == 0 && isSampleAssignment(body, sig, j, k);
			}
		}
		return false;
	}

	private static boolean isSampleAssignment(List<Token> body, List<Integer> sig, int j, int k) {
		if (!text(body, sig, j + 1).equals("=") || text(body, sig, j + 2).equals("=")) return false;
		if (j > 0 && Set.of("+", "-", "*", "/", "<", ">", "!", "=").contains(text(body, sig, j - 1))) return false;
		if (!SAMPLING.contains(text(body, sig, j + 2)) || !text(body, sig, j + 3).equals("(")) return false;
		if (!text(body, sig, j + 4).equals("Sampler0") || !text(body, sig, j + 5).equals(",")) return false;
		int open = j + 3;
		int depth = 0;
		for (int i = open; i < k; i++) {
			String s = text(body, sig, i);
			if (s.equals("(")) {
				depth++;
			} else if (s.equals(")")) {
				if (--depth == 0) return i + 2 < sig.size() && text(body, sig, i + 1).equals(";") && i + 1 < k;
			}
		}
		return false;
	}

	private static String text(List<Token> body, List<Integer> sig, int k) {
		return k >= 0 && k < sig.size() ? body.get(sig.get(k)).text() : "";
	}
}
