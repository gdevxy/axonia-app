package dev.axonia;

import java.nio.file.Path;
import java.util.List;

/**
 * {@link CrossCommunityReferenceGuardTest} over cloud's {@code src/main}, whose closed modules carry no nested
 * {@code sectionTypeId()} site. {@code SsoConnectionService} is the calibration the repository exemption needs: it
 * writes through its store ports directly, so a name-based exemption would have hidden it, and it stays in scope beside
 * the two raw JDBC writers.
 */
class CloudCrossCommunityReferenceGuardTest extends CrossCommunityReferenceGuardTest {

    @Override
    protected List<Path> knownNestedSectionTypeSites() {

        return List.of();
    }

    @Override
    protected List<Path> knownWriters() {

        return List.of(source("broker", "application", "SsoConnectionService.java"),
                source("support", "adapter", "out", "persistence", "JdbcReportReceipts.java"));
    }

    @Override
    protected Path aForwardingController() {

        return source("ring", "adapter", "in", "web", "RingController.java");
    }
}
