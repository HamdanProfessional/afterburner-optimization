package com.afterburner.bench;

import com.afterburner.Afterburner;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class MixinAudit {
	private static final String[] CONFIGS = {"afterburner.mixins.json", "afterburner.client.mixins.json", "afterburner_labs.mixins.json"};

	private MixinAudit() {
	}

	public static void run() {
		ClassLoader loader = Thread.currentThread().getContextClassLoader();
		Set<String> targets = new LinkedHashSet<>();
		List<String> failures = new ArrayList<>();
		int mixinCount = 0;
		for (String config : CONFIGS) {
			JsonObject json;
			try (InputStream in = loader.getResourceAsStream(config)) {
				if (in == null) continue;
				json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			} catch (Exception e) {
				failures.add(config + " : unreadable " + e);
				continue;
			}
			String pkg = json.get("package").getAsString();
			for (String side : new String[] {"mixins", "client", "server"}) {
				if (!json.has(side)) continue;
				if (side.equals("server") && Afterburner.class.getClassLoader() != null && com.afterburner.Platform.isClient()) continue;
				if (side.equals("client") && !com.afterburner.Platform.isClient()) continue;
				JsonArray list = json.getAsJsonArray(side);
				for (JsonElement e : list) {
					mixinCount++;
					String mixin = pkg + "." + e.getAsString();
					try (InputStream in = loader.getResourceAsStream(mixin.replace('.', '/') + ".class")) {
						if (in == null) {
							failures.add(mixin + " : class file not found");
							continue;
						}
						new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
							@Override
							public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
								if (!descriptor.equals("Lorg/spongepowered/asm/mixin/Mixin;")) return null;
								return new AnnotationVisitor(Opcodes.ASM9) {
									@Override
									public AnnotationVisitor visitArray(String name) {
										if (!name.equals("value") && !name.equals("targets")) return null;
										return new AnnotationVisitor(Opcodes.ASM9) {
											@Override
											public void visit(String ignored, Object value) {
												targets.add(value instanceof Type type ? type.getClassName() : value.toString().replace('/', '.'));
											}
										};
									}
								};
							}
						}, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
					} catch (Exception ex) {
						failures.add(mixin + " : unreadable " + ex);
					}
				}
			}
		}
		for (String target : targets) {
			try {
				Class.forName(target, false, loader);
			} catch (ClassNotFoundException e) {
				failures.add(target + " : not found");
			} catch (Throwable t) {
				Throwable root = t;
				while (root.getCause() != null) root = root.getCause();
				failures.add(target + " : " + root);
			}
		}
		for (String failure : failures) Afterburner.LOGGER.error("MIXIN AUDIT FAILED {}", failure);
		Afterburner.LOGGER.info("MIXIN AUDIT: {} mixins, {} target classes, {} failed", mixinCount, targets.size(), failures.size());
		if (Boolean.getBoolean("afterburner.mixinAuditExit") && com.afterburner.Platform.isClient()) {
			net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
			minecraft.execute(minecraft::stop);
		}
	}
}
