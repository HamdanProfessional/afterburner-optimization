package com.afterburner.labs.shaderpack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

public final class PackLoader {
	private static final boolean IDS_OPTION_MACROS = !"false".equals(System.getProperty("afterburner.labs.idOptionMacros"));

	public static final int MAX_ATTACHMENTS = 8;
	private static final List<String> SKY_PROGRAMS = List.of("gbuffers_skybasic", "gbuffers_skytextured");
	private static final List<String> MAIN_PROGRAMS = List.of("gbuffers_terrain_solid", "gbuffers_terrain_cutout", "dh_terrain",
		"gbuffers_water", "dh_water", "gbuffers_block", "gbuffers_block_translucent", "gbuffers_damagedblock", "gbuffers_spidereyes",
		"gbuffers_lightning", "gbuffers_beaconbeam", "gbuffers_textured_lit", "gbuffers_particles", "gbuffers_particles_translucent",
		"gbuffers_weather", "gbuffers_basic", "gbuffers_line", "gbuffers_armor_glint", "gbuffers_entities", "gbuffers_entities_translucent");
	private static final List<String> HAND_PROGRAMS = List.of("gbuffers_hand", "gbuffers_hand_water", "gbuffers_armor_glint");
	private static final Set<String> BEFORE_DEFERRED = Set.of("gbuffers_terrain_solid", "gbuffers_terrain_cutout", "dh_terrain");
	private static final Set<String> AFTER_DEFERRED = Set.of("gbuffers_water", "dh_water");

	public record Program(String name, TranslateTarget.Kind kind, PackPrograms.Source source, GlslPreprocessor.Result vsh,
			GlslPreprocessor.Result fsh, GlslTranslator.Parsed vs, GlslTranslator.Parsed fs, ProgramSettings directives) {
		public int[] drawBuffers() {
			if (this.directives.drawBuffers != null) return this.directives.drawBuffers;
			int[] out = new int[this.fs.outputCount()];
			for (int i = 0; i < out.length; i++) out[i] = i;
			return out;
		}
	}

	public record ComputeProgram(String pass, String path, GlslPreprocessor.Result source, GlslTranslator.Parsed cs,
			ProgramSettings directives) {}

	public static final class Loaded {
		public final String folder;
		public final PackPrograms programSet;
		public final Map<String, Program> programs;
		public final UniformLayout layout;
		public final PackProperties properties;
		public final PackUniforms customUniforms;
		public final Map<String, String> consts;
		public final int[] worldBuffers;
		public final int[] skyBuffers, opaqueBuffers, translucentBuffers, handBuffers;
		public final BlockIdRules blockIds;
		public final PackIdMaps ids;
		public final Map<String, List<ComputeProgram>> computes;
		public final PackImages images;
		public final Map<String, Integer> bufferBlocks;
		public final PackBlending blending;
		public final Map<String, AlphaCutoff> alphaTests;
		public final List<String> warnings;
		public boolean emissionAttribute;

		Loaded(String folder, PackPrograms programSet, Map<String, Program> programs, UniformLayout layout, PackProperties properties,
				PackUniforms customUniforms, Map<String, String> consts, int[] worldBuffers, BlockIdRules blockIds,
				Map<String, List<ComputeProgram>> computes, PackImages images, Map<String, Integer> bufferBlocks, PackIdMaps ids, List<String> warnings) {
			this.folder = folder;
			this.ids = ids;
			this.programSet = programSet;
			this.programs = programs;
			this.layout = layout;
			this.properties = properties;
			this.customUniforms = customUniforms;
			this.consts = consts;
			this.worldBuffers = worldBuffers;
			this.blockIds = blockIds;
			this.computes = computes;
			this.images = images;
			this.bufferBlocks = bufferBlocks;
			this.warnings = warnings;
			this.blending = PackBlending.parse(properties, warnings);
			this.alphaTests = AlphaCutoff.directives(properties, warnings);
			this.skyBuffers = this.passBuffers(SKY_PROGRAMS, Set.of());
			this.opaqueBuffers = this.passBuffers(MAIN_PROGRAMS, AFTER_DEFERRED);
			this.translucentBuffers = this.passBuffers(MAIN_PROGRAMS, BEFORE_DEFERRED);
			this.handBuffers = this.passBuffers(HAND_PROGRAMS, Set.of());
		}

		public boolean splitsWorld() {
			return this.worldBuffers.length > MAX_ATTACHMENTS;
		}

		public int[] buffersOf(String program) {
			if (!this.splitsWorld()) return this.worldBuffers;
			if (this.drawsWith(MAIN_PROGRAMS, AFTER_DEFERRED, program)) return this.opaqueBuffers;
			if (this.drawsWith(MAIN_PROGRAMS, BEFORE_DEFERRED, program)) return this.translucentBuffers;
			if (this.drawsWith(SKY_PROGRAMS, Set.of(), program)) return this.skyBuffers;
			if (this.drawsWith(HAND_PROGRAMS, Set.of(), program)) return this.handBuffers;
			return this.worldBuffers;
		}

		private boolean drawsWith(List<String> slots, Set<String> leftOut, String program) {
			for (String slot : slots) {
				Program p = leftOut.contains(slot) ? null : this.get(slot);
				if (p != null && p.name().equals(program)) return true;
			}
			return false;
		}

		private int[] passBuffers(List<String> slots, Set<String> leftOut) {
			if (!this.splitsWorld()) return this.worldBuffers;
			TreeSet<Integer> buffers = new TreeSet<>();
			for (String slot : slots) {
				Program p = leftOut.contains(slot) ? null : this.get(slot);
				if (p != null) for (int b : p.drawBuffers()) buffers.add(b);
			}
			if (buffers.isEmpty()) buffers.add(this.worldBuffers[0]);
			return buffers.stream().mapToInt(Integer::intValue).toArray();
		}

		public boolean reads(String sampler, boolean beforeComposite) {
			for (Program p : this.programs.values()) {
				if (beforeComposite && compositeStage(p.name())) continue;
				if (p.vs().mentions(sampler) || p.fs().mentions(sampler)) return true;
			}
			for (List<ComputeProgram> list : this.computes.values()) {
				for (ComputeProgram c : list) {
					if (beforeComposite && compositeStage(c.pass())) continue;
					if (c.cs().mentions(sampler)) return true;
				}
			}
			return false;
		}

		private static boolean compositeStage(String name) {
			return name.equals("final") || name.equals("composite") || name.matches("composite[0-9]+");
		}

		public @Nullable Program get(String name) {
			PackPrograms.Source source = this.programSet.get(name);
			return source == null ? null : this.programs.get(source.name());
		}

		public GlslTranslator.Program translate(Program program, TranslateTarget target) throws GlslTranslator.TranslateException {
			return this.translate(program, target, Set.of());
		}

		public GlslTranslator.Program translate(Program program, TranslateTarget target, Set<String> rawSamplers)
				throws GlslTranslator.TranslateException {
			return GlslTranslator.translate(program.vs, program.fs, program.directives.drawBuffers, target, this.layout, rawSamplers);
		}

		public GlslTranslator.Compute translate(ComputeProgram program) throws GlslTranslator.TranslateException {
			return this.translate(program, Set.of());
		}

		public GlslTranslator.Compute translate(ComputeProgram program, Set<String> rawSamplers) throws GlslTranslator.TranslateException {
			return GlslTranslator.translateCompute(program.cs, this.layout, rawSamplers);
		}
	}

	private PackLoader() {
	}

	public static Loaded load(PackFiles pack, String dimensionId, Map<String, String> macros, Map<String, String> constants) throws Exception {
		List<String> warnings = new ArrayList<>();
		Map<String, String> shaderMacros = macros;
		PackFeatures.Declared declared = PackFeatures.Declared.NONE;
		boolean compute = PackFeatures.compute(macros);
		if (PackMacros.IRIS_MACROS && macros.containsKey("IS_IRIS")) {
			PackProperties first = pack.exists("/shaders.properties") ? tryProperties(pack, "/shaders.properties", macros) : null;
			if (first != null) declared = PackFeatures.declared(first);
			List<String> missing = declared.missing(compute);
			if (!missing.isEmpty()) {
				String message = PackFeatures.refusal(missing, compute);
				String origin = first.origin("iris.features.required");
				int colon = origin == null ? -1 : origin.lastIndexOf(':');
				int line = 0;
				if (colon > 0) {
					try {
						line = Integer.parseInt(origin.substring(colon + 1));
					} catch (NumberFormatException ignored) {
					}
				}
				PackErrors.report(null, colon > 0 ? origin.substring(0, colon) : "shaders.properties", line, message);
				throw new PackFeatures.MissingFeatureException(message);
			}
			shaderMacros = PackFeatures.shaderMacros(macros, declared);
		}
		PackProperties dimensions = null;
		if (pack.exists("/dimension.properties")) dimensions = properties(pack, "/dimension.properties", macros, Map.of());
		String folder = PackPrograms.dimensionFolder(pack, dimensions, dimensionId);

		PackPrograms everything = PackPrograms.load(pack, folder, key -> true);
		Map<String, GlslPreprocessor.Result[]> sources = new LinkedHashMap<>();
		Map<String, GlslPreprocessor.Macro> optionMacros = new LinkedHashMap<>();
		Map<String, List<String>> programWarnings = new LinkedHashMap<>();
		for (PackPrograms.Source source : everything.all().values()) {
			List<String> own = new ArrayList<>();
			programWarnings.put(source.name(), own);
			try {
				GlslPreprocessor.Result vsh = preprocess(pack, source.vertex(), shaderMacros);
				GlslPreprocessor.Result fsh = preprocess(pack, source.fragment(), shaderMacros);
				sources.put(source.name(), new GlslPreprocessor.Result[] {vsh, fsh});
				optionMacros.putAll(vsh.macros);
				optionMacros.putAll(fsh.macros);
				for (String w : vsh.warnings) own.add(source.vertex() + ": " + w);
				for (String w : fsh.warnings) own.add(source.fragment() + ": " + w);
			} catch (GlslPreprocessor.PreprocessException e) {
				own.add(source.name() + ": " + e.getMessage());
			}
		}

		GlslPreprocessor propertiesPp = new GlslPreprocessor(pack::read, GlslPreprocessor.Mode.PROPERTIES);
		propertiesPp.defineAll(optionMacros);
		PackMacros.apply(propertiesPp, macros);
		PackProperties properties = pack.exists("/shaders.properties")
			? PackProperties.parse(propertiesPp.process("/shaders.properties"))
			: PackProperties.parse(propertiesPp.processText("/shaders.properties", ""));
		if (shaderMacros != macros && !PackFeatures.declared(properties).equals(declared)) {
			warnings.add("iris.features.required/optional changed with the pack's options; the programs saw the features listed before them");
		}
		boolean farTerrain = macros.containsKey("DISTANT_HORIZONS");
		PackPrograms programSet = PackPrograms.load(pack, folder, key -> {
			if (!farTerrain && key.matches("program\\.(.*/)?dh_.*")) return false;
			String value = properties.get(key);
			if (value == null) return true;
			try {
				return propertiesPp.evaluate(optionExpression(value, optionMacros));
			} catch (GlslPreprocessor.PreprocessException e) {
				warnings.add(key + ": " + e.getMessage());
				return true;
			}
		});
		for (String name : programSet.all().keySet()) warnings.addAll(programWarnings.getOrDefault(name, List.of()));
		for (String name : everything.all().keySet()) if (!programSet.all().containsKey(name)) PackErrors.forgetProgram(name);

		Map<String, Program> programs = new LinkedHashMap<>();
		UniformLayout layout = new UniformLayout();
		Map<String, String> consts = new LinkedHashMap<>();
		for (PackPrograms.Source source : programSet.all().values()) {
			GlslPreprocessor.Result[] pp = sources.get(source.name());
			if (pp == null) continue;
			try {
				GlslTranslator.Parsed vs = GlslTranslator.parse(pp[0], GlslTranslator.Stage.VERTEX);
				GlslTranslator.Parsed fs = GlslTranslator.parse(pp[1], GlslTranslator.Stage.FRAGMENT);
				GlslTranslator.collectUniforms(vs, layout);
				GlslTranslator.collectUniforms(fs, layout);
				ProgramSettings directives = ProgramSettings.of(pp[1]);
				consts.putAll(ProgramSettings.of(pp[0]).consts);
				consts.putAll(directives.consts);
				programs.put(source.name(), new Program(source.name(), kind(source.name()), source, pp[0], pp[1], vs, fs, directives));
			} catch (GlslTranslator.TranslateException e) {
				warnings.add(source.name() + ": " + e.getMessage());
			}
		}
		Map<String, List<ComputeProgram>> computes = new LinkedHashMap<>();
		for (Map.Entry<String, List<String>> e : programSet.computes().entrySet()) {
			List<ComputeProgram> list = new ArrayList<>();
			for (String path : e.getValue()) {
				try {
					GlslPreprocessor.Result source = preprocess(pack, path, shaderMacros);
					for (String w : source.warnings) warnings.add(path + ": " + w);
					GlslTranslator.Parsed cs = GlslTranslator.parse(source, GlslTranslator.Stage.COMPUTE);
					GlslTranslator.collectUniforms(cs, layout);
					list.add(new ComputeProgram(e.getKey(), path, source, cs, ProgramSettings.of(source)));
				} catch (GlslPreprocessor.PreprocessException | GlslTranslator.TranslateException ex) {
					warnings.add(path + ": " + ex.getMessage());
				}
			}
			if (!list.isEmpty()) computes.put(e.getKey(), list);
		}
		if (programs.values().stream().anyMatch(p -> p.kind() == TranslateTarget.Kind.SHADOW)) {
			layout.add(TranslateTarget.SHADOW_FROM_VIEW, "mat4", 0);
			layout.add(TranslateTarget.SHADOW_PROJECTION, "mat4", 0);
		}
		layout.finish();
		layout.setWarningSink(warnings);

		Map<String, Integer> bufferBlocks = new LinkedHashMap<>();
		for (Program p : programs.values()) {
			bufferBlocks.putAll(p.vs.buffers);
			bufferBlocks.putAll(p.fs.buffers);
		}
		for (List<ComputeProgram> list : computes.values()) for (ComputeProgram c : list) bufferBlocks.putAll(c.cs.buffers);
		PackImages images = PackImages.parse(properties, optionMacros);
		warnings.addAll(images.warnings);
		for (Map.Entry<String, Integer> e : bufferBlocks.entrySet()) {
			if (e.getValue() < 0) warnings.add("Storage buffer " + e.getKey() + " has no binding; it won't get a bufferObject");
			else if (!images.buffers.containsKey(e.getValue())) warnings.add("Storage buffer " + e.getKey() + " uses bufferObject." + e.getValue() + ", which shaders.properties doesn't set");
		}

		TreeSet<Integer> world = new TreeSet<>();
		for (Program p : programs.values()) {
			if (p.kind != TranslateTarget.Kind.GBUFFERS) continue;
			for (int b : p.drawBuffers()) world.add(b);
		}
		int[] worldBuffers = world.stream().mapToInt(Integer::intValue).toArray();

		PackUniforms custom = PackUniforms.parse(properties, constants);
		warnings.addAll(custom.warnings());
		BlockIdRules blockIds = BlockIdRules.NONE;
		if (pack.exists("/block.properties")) {
			try {
				blockIds = BlockIdRules.parse(properties(pack, "/block.properties", macros, optionMacros));
				warnings.addAll(blockIds.warnings);
			} catch (GlslPreprocessor.PreprocessException e) {
				warnings.add("block.properties: " + e.getMessage());
			}
		}
		PackIdMaps ids = IDS_OPTION_MACROS ? PackIdMaps.read(pack, macros, optionMacros) : PackIdMaps.read(pack, macros);
		warnings.addAll(ids.warnings);
		IdPalette palette = IdPalette.of(ids, blockIds);
		layout.setIds(palette);
		if (palette.dropped > 0) warnings.add("entity.properties, block.properties and item.properties number more than " + IdPalette.MAX + " things; " + palette.dropped + " read as unnumbered");
		Loaded loaded = new Loaded(folder, programSet, programs, layout, properties, custom, consts, worldBuffers, blockIds, computes, images,
			bufferBlocks, ids, warnings);
		loaded.emissionAttribute = shaderMacros.containsKey(PackFeatures.Flag.BLOCK_EMISSION_ATTRIBUTE.macro());
		return loaded;
	}

	static String optionExpression(String expression, Map<String, GlslPreprocessor.Macro> macros) {
		StringBuilder out = new StringBuilder();
		boolean afterDefined = false;
		for (GlslPreprocessor.Token t : GlslPreprocessor.tokenize(expression)) {
			if (t.kind() == GlslPreprocessor.Kind.IDENT && !afterDefined && !t.text().equals("defined")) {
				GlslPreprocessor.Macro macro = macros.get(t.text());
				if (macro == null || macro.body().isEmpty()) {
					out.append("defined(").append(t.text()).append(')');
					continue;
				}
			}
			if (t.kind() != GlslPreprocessor.Kind.SPACE) afterDefined = t.text().equals("defined") || (afterDefined && t.text().equals("("));
			out.append(t.text());
		}
		return out.toString();
	}

	public static TranslateTarget.Kind kind(String program) {
		if (program.equals("dh_shadow")) return TranslateTarget.Kind.SHADOW;
		if (program.startsWith("gbuffers_") || program.startsWith("dh_")) return TranslateTarget.Kind.GBUFFERS;
		if (program.startsWith("shadow") && !program.startsWith("shadowcomp")) return TranslateTarget.Kind.SHADOW;
		return TranslateTarget.Kind.FULLSCREEN;
	}

	private static @Nullable PackProperties tryProperties(PackFiles pack, String path, Map<String, String> macros) {
		try {
			return properties(pack, path, macros, Map.of());
		} catch (GlslPreprocessor.PreprocessException e) {
			return null;
		}
	}

	private static GlslPreprocessor.Result preprocess(PackFiles pack, String path, Map<String, String> macros)
			throws GlslPreprocessor.PreprocessException {
		GlslPreprocessor pp = new GlslPreprocessor(pack::read, GlslPreprocessor.Mode.GLSL);
		PackMacros.apply(pp, macros);
		return pp.process(path);
	}

	private static PackProperties properties(PackFiles pack, String path, Map<String, String> macros,
			Map<String, GlslPreprocessor.Macro> options) throws GlslPreprocessor.PreprocessException {
		GlslPreprocessor pp = new GlslPreprocessor(pack::read, GlslPreprocessor.Mode.PROPERTIES);
		pp.defineAll(options);
		PackMacros.apply(pp, macros);
		return PackProperties.parse(pp.process(path));
	}
}
