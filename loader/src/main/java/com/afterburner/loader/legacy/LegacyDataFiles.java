package com.afterburner.loader.legacy;

public final class LegacyDataFiles {
    private LegacyDataFiles() {
    }

    public static byte[] migrate(final String path, final byte[] bytes) {
        final byte[] migrated = new DataMigrator(new LegacyReport.Mod(path, false)).migrate(path, bytes);
        return migrated == null ? bytes : migrated;
    }
}
