package com.afterburner;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MixinIndex {
	private static final String[] CONFIGS = {"afterburner.mixins.json", "afterburner.client.mixins.json", "afterburner_labs.mixins.json"};
	private static final Pattern PACKAGE = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"");
	private static final Pattern ARRAY = Pattern.compile("\"(?:mixins|client|server)\"\\s*:\\s*\\[([^\\]]*)]");
	private static final Pattern STRING = Pattern.compile("\"([^\"]+)\"");
	private static volatile Map<String, Set<String>> byTarget;

	private MixinIndex() {
	}

	static Set<String> mixinsOn(String targetClass) {
		Map<String, Set<String>> index = byTarget;
		if (index == null) {
			synchronized (MixinIndex.class) {
				index = byTarget;
				if (index == null) byTarget = index = build();
			}
		}
		return index.getOrDefault(targetClass.replace('/', '.'), Set.of());
	}

	private static Map<String, Set<String>> build() {
		Map<String, Set<String>> index = new HashMap<>();
		ClassLoader loader = MixinIndex.class.getClassLoader();
		for (String config : CONFIGS) {
			try (InputStream in = loader.getResourceAsStream(config)) {
				if (in == null) continue;
				String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
				Matcher pkg = PACKAGE.matcher(json);
				if (!pkg.find()) continue;
				String prefix = pkg.group(1).replace('.', '/') + "/";
				Matcher arrays = ARRAY.matcher(json);
				while (arrays.find()) {
					Matcher names = STRING.matcher(arrays.group(1));
					while (names.find()) read(loader, index, prefix + names.group(1).replace('.', '/') + ".class", names.group(1));
				}
			} catch (IOException | RuntimeException e) {
			}
		}
		return index;
	}

	private static void read(ClassLoader loader, Map<String, Set<String>> index, String resource, String configName) {
		try (InputStream in = loader.getResourceAsStream(resource)) {
			if (in == null) return;
			ClassNode node = new ClassNode();
			new ClassReader(in).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			String simple = configName.substring(configName.lastIndexOf('.') + 1);
			List<AnnotationNode> annotations = new ArrayList<>();
			if (node.invisibleAnnotations != null) annotations.addAll(node.invisibleAnnotations);
			if (node.visibleAnnotations != null) annotations.addAll(node.visibleAnnotations);
			for (AnnotationNode annotation : annotations) {
				if (!"Lorg/spongepowered/asm/mixin/Mixin;".equals(annotation.desc) || annotation.values == null) continue;
				for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
					Object key = annotation.values.get(i), value = annotation.values.get(i + 1);
					if (!(value instanceof List<?> list)) continue;
					for (Object entry : list) {
						String target = entry instanceof Type type ? type.getClassName() : entry instanceof String text ? text.replace('/', '.') : null;
						if (target != null && ("value".equals(key) || "targets".equals(key))) {
							index.computeIfAbsent(target, k -> new HashSet<>()).add(simple);
						}
					}
				}
			}
		} catch (IOException | RuntimeException e) {
		}
	}
}
