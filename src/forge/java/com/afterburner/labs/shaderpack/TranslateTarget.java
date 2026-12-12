package com.afterburner.labs.shaderpack;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class TranslateTarget {
	public enum Kind {
		GBUFFERS,
		SHADOW,
		FULLSCREEN
	}

	public static final Map<String, List<String>> GAME_BLOCKS = new LinkedHashMap<>();

	static {
		GAME_BLOCKS.put("DynamicTransforms", List.of("mat4 ModelViewMat", "mat4 TextureMat", "vec4 ColorModulator", "vec3 ModelOffset"));
		GAME_BLOCKS.put("TerrainUniform", List.of("mat4 ModelViewMat", "ivec2 TextureSize"));
		GAME_BLOCKS.put("ChunkSection", List.of("ivec3 ChunkPosition", "float ChunkVisibility"));
		GAME_BLOCKS.put("Projection", List.of("mat4 ProjMat"));
		GAME_BLOCKS.put("Globals", List.of("ivec3 CameraBlockPos", "float GlintAlpha", "vec3 CameraOffset", "float GameTime", "vec2 ScreenSize",
			"int MenuBlurRadius", "int UseRgss"));
		GAME_BLOCKS.put("Fog", List.of("vec4 FogColor", "float FogEnvironmentalStart", "float FogEnvironmentalEnd", "float FogRenderDistanceStart",
			"float FogRenderDistanceEnd", "float FogSkyEnd", "float FogCloudsEnd"));
		GAME_BLOCKS.put("LodNode", List.of("ivec4 NodeOrigin", "ivec4 NodeFlags"));
		GAME_BLOCKS.put("LodView", List.of("ivec4 DrawnY", "mat4 DhProjection"));
	}

	private static final String FAR_NORMAL = ("(F < 2 ? vec3(0.0, float(F) * 2.0 - 1.0, 0.0) "
		+ ": F < 4 ? vec3(0.0, 0.0, float(F) * 2.0 - 5.0) : vec3(float(F) * 2.0 - 9.0, 0.0, 0.0))").replace("F", "int((Position & 131071u) % 6u)");

	public static final Set<String> PASS_BLOCKS = Set.of("Projection", "Globals", "Fog");

	public static final String HAND_DEPTH = "0.125";

	public static final boolean FADE = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.chunkFade"));

	public final Kind kind;
	public final Map<String, String> inputs;
	public final Set<String> blocks;
	public final Map<String, String> attributes;
	public final String modelViewMatrix;
	public final String projectionMatrix;
	public final String textureMatrix;
	public final Map<String, String> values;
	public final String epilogue;
	public final int @Nullable [] attachments;
	public final @Nullable AlphaCutoff alphaTest;
	public final boolean opaqueLayer;
	public final boolean ids;
	public final boolean idsFromLight;
	public final boolean wide;

	private TranslateTarget(Kind kind, Map<String, String> inputs, Set<String> blocks, Map<String, String> attributes, String modelViewMatrix,
			String projectionMatrix, String textureMatrix, Map<String, String> values, String epilogue, int @Nullable [] attachments,
			@Nullable AlphaCutoff alphaTest, boolean opaqueLayer) {
		this.kind = kind;
		this.inputs = inputs;
		this.blocks = blocks;
		this.attributes = attributes;
		this.modelViewMatrix = modelViewMatrix;
		this.projectionMatrix = projectionMatrix;
		this.textureMatrix = textureMatrix;
		this.values = values;
		this.epilogue = epilogue;
		this.attachments = attachments;
		this.alphaTest = alphaTest;
		this.opaqueLayer = opaqueLayer;
		this.idsFromLight = IdPalette.MOVING && kind != Kind.FULLSCREEN && "ivec2".equals(inputs.get("UV2")) && !inputs.containsKey("UV1")
			&& !inputs.containsKey("ChunkPosition") && !blocks.contains("TerrainUniform") && !blocks.contains("LodNode");
		this.ids = this.idsFromLight || IdPalette.ENABLED && kind != Kind.FULLSCREEN && "ivec2".equals(inputs.get("UV1"))
			&& !inputs.containsKey("ChunkPosition") && !blocks.contains("TerrainUniform");
		this.wide = inputs.containsKey("AbExtra");
	}

	public String idSource() {
		return this.idsFromLight ? "ab_lightOverlay(UV2)" : "UV1";
	}

	public TranslateTarget withAlphaTest(AlphaCutoff test) {
		Map<String, String> values = new LinkedHashMap<>(this.values);
		values.put("alphaTestRef", test.glslReference());
		return new TranslateTarget(this.kind, this.inputs, this.blocks, this.attributes, this.modelViewMatrix, this.projectionMatrix,
			this.textureMatrix, values, this.epilogue, this.attachments, test, this.opaqueLayer);
	}

	public TranslateTarget withOpaqueLayer() {
		return new TranslateTarget(this.kind, this.inputs, this.blocks, this.attributes, this.modelViewMatrix, this.projectionMatrix,
			this.textureMatrix, this.values, this.epilogue, this.attachments, this.alphaTest, true);
	}

	public static TranslateTarget world(Kind kind, Map<String, String> inputs, Collection<String> blocks, boolean hand, Map<String, String> extra,
			int @Nullable [] attachments) {
		Set<String> available = new LinkedHashSet<>();
		for (String block : GAME_BLOCKS.keySet()) if (blocks.contains(block)) available.add(block);
		boolean terrain = available.contains("TerrainUniform");
		if (inputs.containsKey("ChunkPosition")) available.remove("ChunkSection");
		boolean dynamic = available.contains("DynamicTransforms");
		boolean compact = terrain && "uvec4".equals(inputs.get("Position"));
		boolean wide = inputs.containsKey("AbExtra");
		boolean far = available.contains("LodNode") && "uint".equals(inputs.get("Position"));

		Map<String, String> a = new LinkedHashMap<>();
		Map<String, String> values = new LinkedHashMap<>();
		String color = inputs.containsKey("Color") ? "Color" : "vec4(1.0)";
		boolean lightIds = IdPalette.MOVING && !terrain && !far && "ivec2".equals(inputs.get("UV2")) && !inputs.containsKey("UV1")
			&& !inputs.containsKey("ChunkPosition") && kind != Kind.FULLSCREEN;
		String uv2 = inputs.containsKey("UV2") ? (lightIds ? "(UV2 & 255)" : "UV2") : "ivec2(240, 240)";
		String local = inputs.containsKey("Position") ? "Position" : "vec3(0.0)";
		String offset;
		if (far) {
			local = "(vec3(float((Position & 131071u) / 6u % 129u), float(Position >> 20u), float((Position & 131071u) / 774u)) * float(NodeOrigin.w))";
			offset = "(vec3(NodeOrigin.xyz - CameraBlockPos) + CameraOffset)";
			color = "vec4(Color.rgb, 1.0)";
			uv2 = "ivec2((int(round(Color.a * 255.0)) & 15) << 4, (int(round(Color.a * 255.0)) >> 4) << 4)";
		} else if (terrain) {
			offset = "(vec3(ChunkPosition - CameraBlockPos) + CameraOffset)";
			if (compact) {
				local = "(vec3(Position.xyz) * (1.0 / 2048.0) - 8.0 + vec3(float(Position.w & 7u), float((Position.w >> 3u) & 3u), "
					+ "float((Position.w >> 5u) & 7u)) * 16.0)";
				color = wide ? "vec4(Color.rgb, AbExtra.x)" : "vec4(Color.rgb, 1.0)";
				uv2 = "ivec2(int((Position.w >> 8u) & 255u), int(round(Color.a * 255.0)))";
			}
		} else {
			offset = dynamic ? "ModelOffset" : "vec3(0.0)";
		}
		a.put("gl_Vertex", "vec4(" + local + " + " + offset + ", 1.0)");
		a.put("vaPosition", local);
		a.put("gl_Color", dynamic ? "(" + color + " * ColorModulator)" : color);
		a.put("vaColor", color);
		String uv0 = inputs.containsKey("UV0") ? "UV0" : "vec2(0.0)";
		a.put("gl_MultiTexCoord0", "vec4(" + uv0 + ", 0.0, 1.0)");
		a.put("vaUV0", uv0);
		a.put("gl_MultiTexCoord1", "vec4(vec2(" + uv2 + "), 0.0, 1.0)");
		a.put("gl_MultiTexCoord2", "vec4(vec2(" + uv2 + "), 0.0, 1.0)");
		a.put("vaUV2", uv2);
		boolean ids = IdPalette.ENABLED && !terrain && !far && "ivec2".equals(inputs.get("UV1"));
		a.put("vaUV1", inputs.containsKey("UV1") ? (ids ? "(UV1 & 15)" : "UV1") : "ivec2(0, 10)");
		String normal = far ? FAR_NORMAL : inputs.containsKey("Normal") ? "Normal.xyz" : "vec3(0.0, 1.0, 0.0)";
		a.put("gl_Normal", normal);
		a.put("vaNormal", normal);
		if (far) a.put("dhMaterialId", "int((0x98FDC610u >> (((Position >> 17u) & 7u) * 4u)) & 15u)");
		if (compact && inputs.containsKey("AbNormal") && inputs.containsKey("AbBlock") && inputs.containsKey("AbMidTex")) {
			a.put("gl_Normal", "ab_unoct(AbNormal.xy)");
			a.put("vaNormal", "ab_unoct(AbNormal.xy)");
			a.put("at_tangent", "vec4(ab_unoct(AbNormal.zw), (AbBlock.y & 2u) != 0u ? -1.0 : 1.0)");
			a.put("mc_midTexCoord", "vec4(AbMidTex, 0.0, 1.0)");
			a.put("mc_Entity", "vec4(float(AbBlock.x) - 1.0, (AbBlock.y & 1u) != 0u ? 1.0 : -1.0, 0.0, 1.0)");
			a.put("at_midBlock", "vec4((vec3(float((AbBlock.y >> 2u) & 15u), float((AbBlock.y >> 6u) & 15u), float((AbBlock.y >> 10u) & 15u)) + 0.5 "
				+ "- (vec3(Position.xyz) * (1.0 / 2048.0) - 8.0)) * 64.0, " + (wide ? "floor(AbExtra.y * 15.0 + 0.5)" : "0.0") + ")");
		}
		if (terrain && FADE) {
			boolean given = kind != Kind.SHADOW && (available.contains("ChunkSection") || inputs.containsKey("ChunkVisibility"));
			a.put("mc_chunkFade", given ? "ChunkVisibility" : "1.0");
		}
		a.putAll(extra);

		values.put("colorModulator", dynamic ? "ColorModulator" : "vec4(1.0)");
		values.put("modelOffset", offset);
		values.put("chunkOffset", offset);

		StringBuilder epilogue = new StringBuilder();
		if (inputs.containsKey("LineWidth") && inputs.containsKey("Normal") && available.contains("Globals")) {
			epilogue.append("""
				\t{
				\t\tvec4 ab_lineEnd = ab_ProjectionMatrix * (ab_ModelViewMatrix * vec4(Position + Normal.xyz + AB_OFFSET, 1.0));
				\t\tvec3 ab_ndc1 = gl_Position.xyz / gl_Position.w;
				\t\tvec3 ab_ndc2 = ab_lineEnd.xyz / ab_lineEnd.w;
				\t\tvec2 ab_lineDir = normalize((ab_ndc2.xy - ab_ndc1.xy) * ScreenSize);
				\t\tvec2 ab_lineOffset = vec2(-ab_lineDir.y, ab_lineDir.x) * LineWidth / ScreenSize;
				\t\tif (ab_lineOffset.x < 0.0) ab_lineOffset = -ab_lineOffset;
				\t\tif (gl_VertexIndex % 2 != 0) ab_lineOffset = -ab_lineOffset;
				\t\tgl_Position = vec4((ab_ndc1 + vec3(ab_lineOffset, 0.0)) * gl_Position.w, gl_Position.w);
				\t}
				""".replace("AB_OFFSET", offset));
		}
		if (hand) epilogue.append("\tgl_Position.z *= ").append(HAND_DEPTH).append(";\n");

		String modelView = dynamic || terrain ? "ModelViewMat" : "mat4(1.0)";
		String projection = far && available.contains("LodView") ? "DhProjection"
			: !available.contains("Projection") ? "mat4(1.0)" : kind == Kind.SHADOW ? "ProjMat" : "(ab_ToGl * ProjMat)";
		if (kind == Kind.SHADOW && dynamic && !terrain) {
			modelView = "(" + SHADOW_FROM_VIEW + " * ModelViewMat)";
			projection = SHADOW_PROJECTION;
		}
		return new TranslateTarget(kind, inputs, available, a, modelView, projection, dynamic ? "TextureMat" : "mat4(1.0)", values, epilogue.toString(),
			attachments, null, false);
	}

	public static final String SHADOW_FROM_VIEW = "ab_shadowFromView", SHADOW_PROJECTION = "ab_shadowProjection";

	public static TranslateTarget entity(Kind kind, int @Nullable [] attachments) {
		Set<String> blocks = new LinkedHashSet<>(PASS_BLOCKS);
		blocks.add("DynamicTransforms");
		return world(kind, entityInputs(), blocks, false, Map.of(), attachments);
	}

	public static TranslateTarget fullscreen(int @Nullable [] attachments) {
		Map<String, String> a = new LinkedHashMap<>();
		String uv = "vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2)";
		a.put("gl_Vertex", "vec4(" + uv + ", 0.0, 1.0)");
		a.put("vaPosition", "vec3(" + uv + ", 0.0)");
		a.put("gl_MultiTexCoord0", "vec4(" + uv + ", 0.0, 1.0)");
		a.put("vaUV0", uv);
		a.put("gl_Color", "vec4(1.0)");
		a.put("vaColor", "vec4(1.0)");
		a.put("gl_Normal", "vec3(0.0, 0.0, 1.0)");
		a.put("vaNormal", "vec3(0.0, 0.0, 1.0)");
		String ortho = "mat4(2.0, 0.0, 0.0, 0.0, 0.0, 2.0, 0.0, 0.0, 0.0, 0.0, -1.0, 0.0, -1.0, -1.0, 0.0, 1.0)";
		Map<String, String> values = Map.of("colorModulator", "vec4(1.0)", "modelOffset", "vec3(0.0)", "chunkOffset", "vec3(0.0)");
		return new TranslateTarget(Kind.FULLSCREEN, Map.of(), Set.of(), a, "mat4(1.0)", ortho, "mat4(1.0)", values, "", attachments, null, false);
	}

	public static Map<String, String> entityInputs() {
		Map<String, String> m = new LinkedHashMap<>();
		m.put("Position", "vec3");
		m.put("Color", "vec4");
		m.put("UV0", "vec2");
		m.put("UV1", "ivec2");
		m.put("UV2", "ivec2");
		m.put("Normal", "vec3");
		return m;
	}
}
