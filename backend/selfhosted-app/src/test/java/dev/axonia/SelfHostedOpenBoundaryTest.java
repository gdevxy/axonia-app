package dev.axonia;

import java.util.HashSet;
import java.util.Set;

/**
 * {@link OpenCoreBoundaryTest} over selfhosted-app, which is built against core alone: what it may name is its own
 * packages and core's, read from core's source tree.
 */
class SelfHostedOpenBoundaryTest extends OpenCoreBoundaryTest {

    @Override
    protected Set<String> allowedSegments() {

        var allowed = new HashSet<>(super.allowedSegments());
        allowed.addAll(segmentsUnder(RepositoryRoot.file("backend/core/src/main/java/dev/axonia")));
        return allowed;
    }
}
