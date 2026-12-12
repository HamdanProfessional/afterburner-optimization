package com.afterburner.loader.forge;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.IModBusEvent;
import net.minecraftforge.registries.GameData;
import net.minecraftforge.registries.RegisterEvent;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class LiveRegisterLoop {
    private static final String GAME_DATA = Type.getInternalName(GameData.class);
    private static final Method SET_ACTIVE = Access.method(ModLoadingContext.class, "setActiveContainer", ModContainer.class);
    private static final ThreadLocal<List<ModContainer>> TARGETS = new ThreadLocal<>();
    private static final ThreadLocal<Runnable> AFTER_ITEMS = new ThreadLocal<>();

    private LiveRegisterLoop() {}

    static boolean run(final List<ModContainer> containers, final @Nullable Runnable afterItems) {
        final MethodHandle loop = copy();
        if (loop == null) {
            return false;
        }
        TARGETS.set(containers);
        AFTER_ITEMS.set(afterItems);
        try {
            loop.invokeExact();
        } catch (final RuntimeException e) {
            final RuntimeException failure = new RuntimeException("Registration failed for "
                    + String.join(", ", containers.stream().map(ModContainer::getModId).toList()), e.getSuppressed().length > 0 ? null : e);
            for (final Throwable suppressed : e.getSuppressed()) {
                failure.addSuppressed(suppressed);
            }
            throw failure;
        } catch (final Error e) {
            throw e;
        } catch (final Throwable t) {
            throw new RuntimeException(t);
        } finally {
            TARGETS.remove();
            AFTER_ITEMS.remove();
        }
        return true;
    }

    public static void dispatch(final IModBusEvent event) {
        final List<ModContainer> containers = TARGETS.get();
        if (containers == null || !(event instanceof RegisterEvent register)) {
            return;
        }
        for (final ModContainer container : containers) {
            if (container.getModBusGroup() == null) {
                continue;
            }
            Access.invoke(SET_ACTIVE, ModLoadingContext.get(), container);
            try {
                RegisterEvent.getBus(container.getModBusGroup()).post(register);
            } finally {
                Access.invoke(SET_ACTIVE, ModLoadingContext.get(), (Object) null);
            }
        }
        final Runnable afterItems = AFTER_ITEMS.get();
        if (afterItems != null && register.getRegistryKey().equals(net.minecraft.core.registries.Registries.ITEM)) {
            afterItems.run();
        }
    }

    private static @Nullable MethodHandle copy() {
        try {
            final byte[] bytes = LiveMixins.capture(LiveInstrumentation.get(), List.of(GameData.class)).get(GameData.class);
            if (bytes == null) {
                return null;
            }
            final ClassNode source = new ClassNode();
            new ClassReader(bytes).accept(source, 0);
            MethodNode original = null;
            for (final MethodNode method : source.methods) {
                if (method.name.equals("postRegisterEvents") && method.desc.equals("()V") && (method.access & Opcodes.ACC_STATIC) != 0) {
                    original = method;
                }
            }
            if (original == null) {
                return null;
            }
            final MethodNode loop = new MethodNode(Opcodes.ASM9, Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "run", "()V", null, null);
            original.accept(loop);
            loop.name = "run";
            loop.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
            loop.visibleAnnotations = null;
            loop.invisibleAnnotations = null;
            boolean dispatches = false;
            for (final AbstractInsnNode insn : loop.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call)) {
                    continue;
                }
                if (call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.equals("net/minecraftforge/fml/ModLoader")
                        && call.name.equals("postEventWrapContainerInModOrder")) {
                    call.owner = Type.getInternalName(LiveRegisterLoop.class);
                    call.name = "dispatch";
                    call.desc = "(" + Type.getDescriptor(IModBusEvent.class) + ")V";
                    call.itf = false;
                    dispatches = true;
                } else if (startOnly(call)) {
                    loop.instructions.insertBefore(call, skip(call));
                    loop.instructions.remove(call);
                }
            }
            if (!dispatches) {
                return null;
            }
            final ClassNode copy = new ClassNode();
            copy.version = source.version;
            copy.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER;
            copy.name = GAME_DATA + "$AfterburnerRegisterLoop";
            copy.superName = "java/lang/Object";
            copy.methods.add(loop);
            final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            copy.accept(writer);
            final Module forge = GameData.class.getModule();
            final Module ours = LiveRegisterLoop.class.getModule();
            if (forge.isNamed() && !forge.canRead(ours)) {
                LiveInstrumentation.get().redefineModule(forge, java.util.Set.of(ours), java.util.Map.of(), java.util.Map.of(),
                        java.util.Set.of(), java.util.Map.of());
            }
            final MethodHandles.Lookup lookup = LiveMixinBootstraps.trusted().in(GameData.class)
                    .defineHiddenClass(writer.toByteArray(), true, MethodHandles.Lookup.ClassOption.NESTMATE);
            return lookup.findStatic(lookup.lookupClass(), "run", MethodType.methodType(void.class));
        } catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
            LiveForgeMods.LOGGER.warn("Could not copy Forge's registration loop; firing the register events directly", e);
            return null;
        }
    }

    private static boolean startOnly(final MethodInsnNode call) {
        return switch (call.name) {
            case "revertTo" -> call.owner.equals(GAME_DATA);
            case "fatal" -> call.owner.equals("org/apache/logging/log4j/Logger");
            case "modifyAttributes" -> call.owner.equals("net/minecraftforge/common/ForgeHooks");
            case "fireSpawnPlacementEvent" -> call.owner.equals("net/minecraft/world/entity/SpawnPlacements");
            case "sortTabs" -> call.owner.equals("net/minecraftforge/common/CreativeModeTabRegistry");
            default -> false;
        };
    }

    private static InsnList skip(final MethodInsnNode call) {
        final InsnList list = new InsnList();
        final Type[] arguments = Type.getArgumentTypes(call.desc);
        for (int i = arguments.length - 1; i >= 0; i--) {
            list.add(new InsnNode(arguments[i].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
        }
        if (call.getOpcode() != Opcodes.INVOKESTATIC) {
            list.add(new InsnNode(Opcodes.POP));
        }
        switch (Type.getReturnType(call.desc).getSort()) {
            case Type.VOID -> { }
            case Type.LONG -> list.add(new InsnNode(Opcodes.LCONST_0));
            case Type.FLOAT -> list.add(new InsnNode(Opcodes.FCONST_0));
            case Type.DOUBLE -> list.add(new InsnNode(Opcodes.DCONST_0));
            case Type.OBJECT, Type.ARRAY -> list.add(new InsnNode(Opcodes.ACONST_NULL));
            default -> list.add(new InsnNode(Opcodes.ICONST_0));
        }
        return list;
    }
}
