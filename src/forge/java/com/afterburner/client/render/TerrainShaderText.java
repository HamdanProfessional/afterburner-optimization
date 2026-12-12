package com.afterburner.client.render;

import com.afterburner.client.Addons;
import com.mojang.blaze3d.shaders.ShaderType;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.function.BiFunction;

public final class TerrainShaderText {
	private static final Identifier VANILLA = Identifier.fromNamespaceAndPath("minecraft", "core/terrain");

	private static final String FADE = "color = mix(FogColor * vec4(1, 1, 1, color.a), color, ChunkVisibility);";
	private static final String FOG_RETURN = "fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);";
	private static final String FOG_VERTEX = "cylindricalVertexDistance = fog_cylindrical_distance(pos);";

	private static final ThreadLocal<Boolean> LOOKING = new ThreadLocal<>();

	private TerrainShaderText() {
	}

	public static boolean looking() {
		return LOOKING.get() != null;
	}

	public static @Nullable String skipFinishedFade(Identifier id, ShaderType type, @Nullable String source) {
		if (source == null || type != ShaderType.FRAGMENT || !id.equals(VANILLA) || Addons.shaderPackActive()) return source;
		if (!source.contains(FADE)) return source;
		return source.replace(FADE, "if (ChunkVisibility < 1.0) { " + FADE + " }");
	}

	public static @Nullable String fogPerVertex(BiFunction<Identifier, ShaderType, String> sources, Identifier id, ShaderType type, @Nullable String source) {
		if (source == null || Addons.shaderPackActive() || !id.equals(VANILLA)) return source;
		boolean fragment = type == ShaderType.FRAGMENT;
		if (!fragment && type != ShaderType.VERTEX) return source;
		if (!pairIntact(sources)) return source;
		if (fragment) {
			return source.replace(FOG_RETURN, "fragColor = vec4(mix(color.rgb, FogColor.rgb, sphericalVertexDistance * FogColor.a), color.a);");
		}
		int end = mainEnd(source);
		return source.substring(0, end)
				+ "\n    sphericalVertexDistance = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);\n"
				+ source.substring(end);
	}

	private static boolean pairIntact(BiFunction<Identifier, ShaderType, String> sources) {
		LOOKING.set(Boolean.TRUE);
		try {
			String fragment = sources.apply(VANILLA, ShaderType.FRAGMENT);
			String vertex = sources.apply(VANILLA, ShaderType.VERTEX);
			return fragment != null && fragment.contains(FOG_RETURN) && vertexIntact(vertex);
		} finally {
			LOOKING.remove();
		}
	}

	private static boolean vertexIntact(@Nullable String vertex) {
		if (vertex == null || !vertex.contains(FOG_VERTEX)) return false;
		int end = mainEnd(vertex);
		return end > vertex.indexOf(FOG_VERTEX) && vertex.lastIndexOf("void main", end) < vertex.indexOf(FOG_VERTEX);
	}

	private static int mainEnd(String source) {
		int start = source.indexOf("void main");
		if (start < 0) return -1;
		int open = source.indexOf('{', start);
		if (open < 0) return -1;
		int depth = 0;
		for (int i = open; i < source.length(); i++) {
			char c = source.charAt(i);
			if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '/') {
				int line = source.indexOf('\n', i);
				if (line < 0) return -1;
				i = line;
			} else if (c == '/' && i + 1 < source.length() && source.charAt(i + 1) == '*') {
				int close = source.indexOf("*/", i + 2);
				if (close < 0) return -1;
				i = close + 1;
			} else if (c == '{') {
				depth++;
			} else if (c == '}' && --depth == 0) {
				return i;
			}
		}
		return -1;
	}
}
