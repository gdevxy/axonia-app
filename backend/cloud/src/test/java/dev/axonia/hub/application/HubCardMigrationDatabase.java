package dev.axonia.hub.application;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import dev.axonia.CloudMigrationChain;
import dev.axonia.DedicatedPostgresContainer;

/**
 * A Postgres of its own, migrated one step at a time, for the two halves of the hub card move. Each half runs for real
 * against the schema it was written for, so neither test alters {@code organization} on the container every other test
 * reads.
 */
final class HubCardMigrationDatabase {

    static final String BEFORE_THE_CARD = "115";
    static final String EXPANDED = "116";
    static final String CONTRACTED = "117";

    private final DedicatedPostgresContainer pg = new DedicatedPostgresContainer();

    void start() {

        pg.start();
    }

    void stop() {

        pg.stop();
    }

    void migrateTo(String version) {

        CloudMigrationChain.CLOUD.upTo(pg, version).migrate();
    }

    /** As the schema owner, which bypasses row-level security. */
    NamedParameterJdbcTemplate asOwner() {

        return new NamedParameterJdbcTemplate(
                new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword()));
    }

    /** As the runtime role with no Organization in scope, the way the anonymous public directory reads. */
    NamedParameterJdbcTemplate asAppWithNoScope() {

        return new NamedParameterJdbcTemplate(new DriverManagerDataSource(pg.getJdbcUrl(), "axonia_app", "axonia_app"));
    }

    List<String> columnsOf(String table) {

        return asOwner().queryForList(
                "SELECT column_name FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND table_name = :table",
                Map.of("table", table), String.class);
    }
}
