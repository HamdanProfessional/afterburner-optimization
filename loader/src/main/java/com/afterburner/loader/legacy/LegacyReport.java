package com.afterburner.loader.legacy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class LegacyReport {
    public static final class Mod {
        public final String file;
        public final boolean top;
        public final Set<String> modIds = new LinkedHashSet<>();
        public int classes;
        public int translatedClasses;
        public final List<String> nested = new ArrayList<>();
        public final List<String> problems = new ArrayList<>();
        public final Map<String, Integer> migrated = new TreeMap<>();
        public int mixinsKept;
        public final List<String> mixinsDropped = new ArrayList<>();
        public final List<String> mixinsRetargeted = new ArrayList<>();
        public final List<String> injectorsDropped = new ArrayList<>();
        public final Map<String, Integer> missing = new TreeMap<>();
        public final Map<String, Integer> abstractCallbacks = new TreeMap<>();
        public final Set<String> brokenClasses = new LinkedHashSet<>();
        public final List<String> methodsCut = new ArrayList<>();
        public int gapCalls;
        public String status = "converted";
        Mod(final String file, final boolean top) {
            this.file = file;
            this.top = top;
        }

        public void migrated(final String kind) {
            migrated.merge(kind, 1, Integer::sum);
        }
    }

    private final Map<String, Mod> mods = new LinkedHashMap<>();
    private final Map<String, Integer> fired = new LinkedHashMap<>();

    public synchronized Mod mod(final String file, final boolean top) {
        return mods.computeIfAbsent(file, f -> new Mod(f, top));
    }

    public synchronized List<Mod> mods() {
        return List.copyOf(mods.values());
    }

    public synchronized void fired(final Map<String, Integer> counts) {
        counts.forEach((k, v) -> fired.merge(k, v, Integer::sum));
    }

    public synchronized String text(final int listLimit) {
        final StringBuilder out = new StringBuilder();
        out.append("Afterburner legacy mods: Forge 1.21.x mods translated to run on Forge 26.3\n");
        out.append("==========================================================================\n\n");
        for (final Mod mod : mods.values()) {
            out.append(mod.top ? "" : "  (nested) ").append(mod.file).append("  ->  ").append(mod.status);
            if (!mod.abstractCallbacks.isEmpty()) {
                out.append(" (some callbacks abstract)");
            }
            out.append('\n');
            if (!mod.modIds.isEmpty()) {
                out.append("  mods         : ").append(String.join(", ", mod.modIds)).append('\n');
            }
            out.append("  classes      : ").append(mod.classes).append(" (").append(mod.translatedClasses).append(" changed)\n");
            if (!mod.nested.isEmpty()) {
                out.append("  nested jars  : ").append(String.join(", ", mod.nested)).append('\n');
            }
            if (!mod.migrated.isEmpty()) {
                out.append("  data updated : ").append(mod.migrated).append('\n');
            }
            if (mod.mixinsKept > 0 || !mod.mixinsDropped.isEmpty() || !mod.mixinsRetargeted.isEmpty()) {
                out.append("  mixins       : ").append(mod.mixinsKept).append(" kept, ").append(mod.mixinsDropped.size()).append(" dropped, ")
                        .append(mod.mixinsRetargeted.size()).append(" retargeted, ")
                        .append(mod.injectorsDropped.size()).append(" injectors dropped\n");
                list(out, "    dropped: ", mod.mixinsDropped, listLimit);
                list(out, "    retargeted: ", mod.mixinsRetargeted, listLimit);
                list(out, "    injector: ", mod.injectorsDropped, listLimit);
            }
            if (!mod.brokenClasses.isEmpty()) {
                out.append("  can't load   : ").append(mod.brokenClasses.size()).append(" classes (a supertype is missing)\n");
                list(out, "    ", List.copyOf(mod.brokenClasses), listLimit);
            }
            if (!mod.methodsCut.isEmpty()) {
                out.append("  cut code     : ").append(mod.methodsCut.size())
                        .append(" places (they use a class that can't load where the JVM checks types before the code runs, which"
                                + " would stop the whole class or the code making a lambda; each throws NoClassDefFoundError when"
                                + " called)\n");
                list(out, "    ", mod.methodsCut, listLimit);
            }
            if (mod.gapCalls > 0) {
                out.append("  gap calls    : ").append(mod.gapCalls)
                        .append(" calls into code that uses something 26.3 lacks; one that meets it is skipped from then on,"
                                + " and the code around it goes on\n");
            }
            if (!mod.missing.isEmpty()) {
                out.append("  missing      : ").append(mod.missing.size()).append(" game references 26.3 doesn't have (code using them fails when it runs)\n");
                final List<String> lines = new ArrayList<>();
                mod.missing.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                        .forEach(e -> lines.add(e.getKey() + "  (" + e.getValue() + " classes)"));
                list(out, "    ", lines, listLimit);
            }
            if (!mod.abstractCallbacks.isEmpty()) {
                out.append("  abstract     : ").append(mod.abstractCallbacks.size())
                        .append(" game callbacks a 1.21 class leaves unimplemented (AbstractMethodError when the game calls one)\n");
                final List<String> lines = new ArrayList<>();
                mod.abstractCallbacks.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                        .forEach(e -> lines.add(e.getKey() + "  (" + e.getValue() + " classes)"));
                list(out, "    ", lines, listLimit);
            }
            list(out, "  problem: ", mod.problems, listLimit);
            out.append('\n');
        }
        if (!fired.isEmpty()) {
            out.append("Rules used\n----------\n");
            fired.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                    .forEach(e -> out.append(String.format("%6d  %s%n", e.getValue(), e.getKey())));
        }
        return out.toString();
    }

    private static void list(final StringBuilder out, final String prefix, final List<String> items, final int limit) {
        int shown = 0;
        for (final String item : items) {
            if (shown++ >= limit) {
                out.append(prefix).append("... ").append(items.size() - limit).append(" more\n");
                return;
            }
            out.append(prefix).append(item).append('\n');
        }
    }
}
