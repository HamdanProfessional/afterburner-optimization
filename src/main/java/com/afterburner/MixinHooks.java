package com.afterburner;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class MixinHooks implements IExtension {
	private static final Set<String> KINDS = Set.of("Inject", "Redirect", "ModifyArg", "ModifyArgs", "ModifyVariable", "ModifyConstant",
			"WrapOperation", "WrapMethod", "WrapWithCondition", "ModifyExpressionValue", "ModifyReturnValue", "ModifyReceiver");
	private static final Map<String, Map<String, List<String>>> EXPECTED = new ConcurrentHashMap<>();
	private static boolean registered;

	private MixinHooks() {
	}

	static synchronized void register() {
		if (registered) return;
		registered = true;
		IMixinTransformer transformer = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
		Extensions extensions = (Extensions) transformer.getExtensions();
		extensions.add(new MixinHooks());
		extensions.select(MixinEnvironment.getCurrentEnvironment());
	}

	static void expect(String target, IMixinInfo mixin) {
		List<String> hooks = hooksOf(mixin);
		if (!hooks.isEmpty()) {
			EXPECTED.computeIfAbsent(target.replace('.', '/'), t -> new ConcurrentHashMap<>()).put(mixin.getClassName(), hooks);
		}
	}

	private static List<String> hooksOf(IMixinInfo mixin) {
		List<String> hooks = new ArrayList<>();
		for (MethodNode m : mixin.getClassNode(ClassReader.SKIP_CODE | ClassReader.SKIP_FRAMES).methods) {
			if (required(m.invisibleAnnotations) || required(m.visibleAnnotations)) hooks.add(m.name);
		}
		return hooks;
	}

	private static boolean required(List<AnnotationNode> annotations) {
		if (annotations == null) return false;
		for (AnnotationNode a : annotations) {
			if (!KINDS.contains(a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1))) continue;
			if (a.values != null) {
				for (int i = 0; i + 1 < a.values.size(); i += 2) {
					if ("require".equals(a.values.get(i)) && Integer.valueOf(0).equals(a.values.get(i + 1))) return false;
				}
			}
			return true;
		}
		return false;
	}

	private static List<String> missing(ClassNode target, List<String> hooks) {
		Set<String> called = new HashSet<>();
		for (MethodNode m : target.methods) {
			for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
				if (i instanceof MethodInsnNode call) called.add(call.name);
			}
		}
		List<String> missing = new ArrayList<>();
		for (String hook : hooks) {
			String merged = "$" + hook;
			if (!called.contains(hook) && called.stream().noneMatch(name -> name.endsWith(merged))) missing.add(hook);
		}
		return missing;
	}

	@Override
	public void export(MixinEnvironment env, String name, boolean force, ClassNode classNode) {
		Map<String, List<String>> mixins = EXPECTED.remove(name.replace('.', '/'));
		if (mixins == null) return;
		mixins.forEach((mixin, hooks) -> {
			boolean forced = MixinFailures.FAIL_HOOK != null && mixin.endsWith("." + MixinFailures.FAIL_HOOK);
			List<String> missing = forced ? hooks : missing(classNode, hooks);
			if (!missing.isEmpty()) MixinFailures.hookMissing(mixin, classNode.name.replace('/', '.'), missing);
		});
	}

	@Override
	public boolean checkActive(MixinEnvironment environment) {
		return true;
	}

	@Override
	public void preApply(ITargetClassContext context) {
	}

	@Override
	public void postApply(ITargetClassContext context) {
	}
}
