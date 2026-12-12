package com.afterburner.loader.legacy;

import java.util.List;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

final class MixinHandlerGuard {
    private static final String GUARD = "com/afterburner/loader/legacy/runtime/LegacyMixinGuard";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String MODIFY_ARG = "Lorg/spongepowered/asm/mixin/injection/ModifyArg;";
    private static final String MODIFY_VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
    private static final String MODIFY_CONSTANT = "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;";
    private static final String MODIFY_EXPRESSION_VALUE = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    private static final String MODIFY_RETURN_VALUE = "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;";
    private static final String MODIFY_RECEIVER = "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;";
    private static final String WRAP_WITH_CONDITION = "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;";
    private static final String WRAP_WITH_CONDITION_V2 = "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;";
    private static final int NONE = 0;
    private static final int VOID = 1;
    private static final int FIRST = 2;
    private static final int TRUE = 3;

    private MixinHandlerGuard() {
    }

    static int guard(final ClassNode node, final LegacyReport.Mod mod) {
        final String modId = mod.modIds.isEmpty() ? "" : mod.modIds.iterator().next();
        final String mixin = node.name.substring(node.name.lastIndexOf('/') + 1);
        int guarded = 0;
        for (final MethodNode method : node.methods) {
            if (method.name.startsWith("<") || method.instructions.size() == 0
                    || (method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) {
                continue;
            }
            final int kind = kind(method);
            if (kind == NONE) {
                continue;
            }
            final String key = modId + "|" + mixin + "." + method.name;
            if (alreadyGuarded(method, key)) {
                continue;
            }
            guard(method, key, kind);
            guarded++;
        }
        return guarded;
    }

    private static int kind(final MethodNode method) {
        final Type returns = Type.getReturnType(method.desc);
        final Type[] args = Type.getArgumentTypes(method.desc);
        final int visible = kind(method.visibleAnnotations, returns, args);
        return visible != NONE ? visible : kind(method.invisibleAnnotations, returns, args);
    }

    private static int kind(final List<AnnotationNode> annotations, final Type returns, final Type[] args) {
        if (annotations == null) {
            return NONE;
        }
        for (final AnnotationNode annotation : annotations) {
            if (INJECT.equals(annotation.desc) && returns.getSort() == Type.VOID) {
                return VOID;
            }
            if ((MODIFY_ARG.equals(annotation.desc) || MODIFY_VARIABLE.equals(annotation.desc) || MODIFY_CONSTANT.equals(annotation.desc)
                    || MODIFY_EXPRESSION_VALUE.equals(annotation.desc) || MODIFY_RETURN_VALUE.equals(annotation.desc)
                    || MODIFY_RECEIVER.equals(annotation.desc)) && args.length > 0 && args[0].equals(returns)) {
                return FIRST;
            }
            if ((WRAP_WITH_CONDITION.equals(annotation.desc) || WRAP_WITH_CONDITION_V2.equals(annotation.desc))
                    && returns.getSort() == Type.BOOLEAN) {
                return TRUE;
            }
        }
        return NONE;
    }

    private static void guard(final MethodNode method, final String key, final int kind) {
        final LabelNode start = new LabelNode();
        final LabelNode end = new LabelNode();
        final LabelNode handler = new LabelNode();
        final int slot = localSlot(method);

        final InsnList prologue = new InsnList();
        prologue.add(new LdcInsnNode(key));
        prologue.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "off", "(Ljava/lang/String;)Z", false));
        prologue.add(new JumpInsnNode(Opcodes.IFEQ, start));
        standIn(method, kind, prologue);
        prologue.add(start);
        method.instructions.insert(prologue);

        method.instructions.add(end);
        final InsnList catcher = new InsnList();
        catcher.add(handler);
        catcher.add(new VarInsnNode(Opcodes.ASTORE, slot));
        catcher.add(new LdcInsnNode(key));
        catcher.add(new VarInsnNode(Opcodes.ALOAD, slot));
        catcher.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "failed", "(Ljava/lang/String;Ljava/lang/Throwable;)V", false));
        standIn(method, kind, catcher);
        method.instructions.add(catcher);

        method.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
        method.maxLocals = Math.max(method.maxLocals, slot + 1);
    }

    private static void standIn(final MethodNode method, final int kind, final InsnList out) {
        if (kind == VOID) {
            out.add(new InsnNode(Opcodes.RETURN));
        } else if (kind == TRUE) {
            out.add(new InsnNode(Opcodes.ICONST_1));
            out.add(new InsnNode(Opcodes.IRETURN));
        } else {
            final Type first = Type.getArgumentTypes(method.desc)[0];
            final int slot = (method.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
            out.add(new VarInsnNode(first.getOpcode(Opcodes.ILOAD), slot));
            out.add(new InsnNode(first.getOpcode(Opcodes.IRETURN)));
        }
    }

    private static int localSlot(final MethodNode method) {
        int slots = (method.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (final Type arg : Type.getArgumentTypes(method.desc)) {
            slots += arg.getSize();
        }
        return Math.max(method.maxLocals, slots);
    }

    private static boolean alreadyGuarded(final MethodNode method, final String key) {
        for (final AbstractInsnNode insn : method.instructions) {
            if (insn instanceof LdcInsnNode ldc && key.equals(ldc.cst) && insn.getNext() instanceof MethodInsnNode call
                    && GUARD.equals(call.owner) && "off".equals(call.name)) {
                return true;
            }
        }
        return false;
    }
}
