package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class LegacyGlslPreprocessor {
    private static final Pattern IMPORT = Pattern.compile("^\\s*#moj_import\\s+(?:<([^>]+)>|\"([^\"]+)\")\\s*$");

    public List<String> process(final String source) {
        final List<String> lines = new ArrayList<>();
        for (final String line : source.split("\\R", -1)) {
            final Matcher matcher = IMPORT.matcher(line);
            if (matcher.matches()) {
                final boolean quoted = matcher.group(1) == null;
                final String name = quoted ? matcher.group(2) : matcher.group(1);
                final String imported = applyImport(quoted, name);
                if (imported != null) {
                    lines.addAll(process(imported));
                }
            } else {
                lines.add(line);
            }
        }
        return lines;
    }

    public abstract String applyImport(boolean quoted, String name);
}
