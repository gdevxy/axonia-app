package dev.axonia;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code /sql/cloud-cleanup.sql} empties every table only the Cloud has, each named once, and none that
 * {@code /sql/cleanup.sql} already names; {@code CleanupScriptCoverageTest} holds that script to the open schema.
 */
class CloudCleanupScriptCoverageTest extends JdbcTestSupport {

    private static final String CLOUD_CLEANUP = "/sql/cloud-cleanup.sql";

    private static final String OPEN_CLEANUP = "/sql/cleanup.sql";

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void theCloudCleanupNamesEveryTableOnlyTheCloudHasOnce() {

        // given
        var onlyTheCloudHas = new ArrayList<>(CleanupScript.liveTables(jdbc));
        onlyTheCloudHas.removeAll(CleanupScript.tablesNamedBy(OPEN_CLEANUP));

        // when
        var named = CleanupScript.tablesNamedBy(CLOUD_CLEANUP);

        // then
        assertThat(named)
                .as("tables %s names, against the Cloud's tables that %s does not name: name a new Cloud "
                        + "table in it, once, and drop a table that is gone", CLOUD_CLEANUP, OPEN_CLEANUP)
                .isNotEmpty().containsExactlyInAnyOrderElementsOf(onlyTheCloudHas);
    }

    @Test
    void noTableIsNamedByBothCleanups() {

        // when
        var namedTwice = new ArrayList<>(CleanupScript.tablesNamedBy(CLOUD_CLEANUP));
        namedTwice.retainAll(CleanupScript.tablesNamedBy(OPEN_CLEANUP));

        // then
        assertThat(namedTwice).as("tables both %s and %s name: an open table belongs to %s only", CLOUD_CLEANUP,
                OPEN_CLEANUP, OPEN_CLEANUP).isEmpty();
    }
}
