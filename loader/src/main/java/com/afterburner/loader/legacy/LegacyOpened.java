package com.afterburner.loader.legacy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.objectweb.asm.Opcodes;

final class LegacyOpened {
    private static final Set<String> MEMBERS = load();

    private LegacyOpened() {
    }

    static Integer method(final String owner, final String name, final String desc, final Integer access) {
        return access != null && MEMBERS.contains(owner + " " + name + desc) ? open(access) : access;
    }

    static Integer field(final String owner, final String name, final Integer access) {
        return access != null && MEMBERS.contains(owner + " " + name) ? open(access) : access;
    }

    private static int open(final int access) {
        return access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PUBLIC;
    }

    private static Set<String> load() {
        final Set<String> members = new HashSet<>();
        try (InputStream in = LegacyOpened.class.getResourceAsStream("/META-INF/accesstransformer.cfg")) {
            if (in == null) {
                return members;
            }
            for (final String raw : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                final int hash = raw.indexOf('#');
                final String line = (hash >= 0 ? raw.substring(0, hash) : raw).trim();
                final String[] parts = line.split("\\s+");
                if (parts.length == 3) {
                    members.add(parts[1].replace('.', '/') + " " + parts[2]);
                }
            }
        } catch (final IOException e) {
        }
        return members;
    }
}
