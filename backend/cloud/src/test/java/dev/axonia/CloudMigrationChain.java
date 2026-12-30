package dev.axonia;

import java.util.List;
import java.util.Map;

/** The Cloud edition's migration chain, for the Cloud tests that build a database of their own. */
public final class CloudMigrationChain {

    private static final Map<String, String> PLACEHOLDERS = Map.of("app-password", "axonia_app",
            "backoffice-read-password", "backoffice_read", "communication-read-password", "communication_read");

    /** The history up to the cut-over alone: the chain production ran before the folders were split. */
    public static final MigrationChain HISTORY = new MigrationChain(List.of("classpath:db/cloud_history"),
            PLACEHOLDERS);

    public static final MigrationChain CLOUD = new MigrationChain(
            List.of("classpath:db/cloud_history", "classpath:db/migration", "classpath:db/cloud"), PLACEHOLDERS);

    private CloudMigrationChain() {
    }
}
