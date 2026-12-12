package com.afterburner.loader.forge;

import java.io.IOException;
import java.io.OutputStream;
import java.lang.instrument.Instrumentation;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import javax.management.ObjectName;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

final class LiveInstrumentation {
    private static final String PROPERTY = "afterburner.loader.instrumentation";
    private static final String AGENT_CLASS = "afterburner/agent/AfterburnerLoaderAgent";

    private static volatile @Nullable Instrumentation instance;
    private static volatile @Nullable String failure;

    private LiveInstrumentation() {}

    static synchronized Instrumentation get() {
        final Instrumentation known = instance;
        if (known != null) {
            return known;
        }
        if (failure != null) {
            throw new IllegalStateException(failure);
        }
        try {
            final Instrumentation loaded = load();
            instance = loaded;
            return loaded;
        } catch (final Throwable t) {
            failure = "Java's class redefinition isn't available in this game (" + LiveModLoad.rootMessage(t) + ")";
            LiveForgeMods.LOGGER.error("Could not load the class redefinition agent", t);
            throw new IllegalStateException(failure, t);
        }
    }

    private static Instrumentation load() throws Exception {
        Object existing = System.getProperties().get(PROPERTY);
        if (!(existing instanceof Instrumentation)) {
            final Path jar = writeAgentJar();
            final String library = instrumentLibrary();
            final Object result = ManagementFactory.getPlatformMBeanServer().invoke(
                    new ObjectName("com.sun.management:type=DiagnosticCommand"), "jvmtiAgentLoad",
                    new Object[] {new String[] {library, jar.toString()}}, new String[] {String[].class.getName()});
            existing = System.getProperties().get(PROPERTY);
            if (!(existing instanceof Instrumentation)) {
                throw new IllegalStateException("the JVM did not load the agent: " + String.valueOf(result).strip());
            }
        }
        System.getProperties().remove(PROPERTY);
        final Instrumentation instrumentation = (Instrumentation) existing;
        if (!instrumentation.isRedefineClassesSupported() || !instrumentation.isRetransformClassesSupported()) {
            throw new IllegalStateException("this Java VM can't redefine classes");
        }
        LiveForgeMods.LOGGER.info("Class redefinition is available");
        return instrumentation;
    }

    private static String instrumentLibrary() {
        final Path home = Path.of(System.getProperty("java.home"));
        final String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            return home.resolve("bin").resolve("instrument.dll").toString();
        }
        return home.resolve("lib").resolve(os.contains("mac") ? "libinstrument.dylib" : "libinstrument.so").toString();
    }

    private static Path writeAgentJar() throws IOException {
        final Path dir = FMLPaths.GAMEDIR.get().resolve("afterburner").resolve("cache").resolve("agent");
        Files.createDirectories(dir);
        final Path jar = Files.createTempFile(dir, "agent-", ".jar");
        jar.toFile().deleteOnExit();
        final Manifest manifest = new Manifest();
        final Attributes attributes = manifest.getMainAttributes();
        attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        attributes.putValue("Agent-Class", AGENT_CLASS.replace('/', '.'));
        attributes.putValue("Can-Redefine-Classes", "true");
        attributes.putValue("Can-Retransform-Classes", "true");
        try (OutputStream file = Files.newOutputStream(jar); JarOutputStream out = new JarOutputStream(file, manifest)) {
            out.putNextEntry(new JarEntry(AGENT_CLASS + ".class"));
            out.write(agentClass());
            out.closeEntry();
        }
        return jar;
    }

    private static byte[] agentClass() {
        final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, AGENT_CLASS, null, "java/lang/Object", null);
        final MethodVisitor main = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "agentmain",
                "(Ljava/lang/String;Ljava/lang/instrument/Instrumentation;)V", null, null);
        main.visitCode();
        main.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "getProperties", "()Ljava/util/Properties;", false);
        main.visitLdcInsn(PROPERTY);
        main.visitVarInsn(Opcodes.ALOAD, 1);
        main.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/util/Properties", "put", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
        main.visitInsn(Opcodes.POP);
        main.visitInsn(Opcodes.RETURN);
        main.visitMaxs(0, 0);
        main.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
