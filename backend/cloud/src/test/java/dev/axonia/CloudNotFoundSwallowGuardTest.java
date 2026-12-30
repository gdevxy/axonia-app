package dev.axonia;

import java.util.Set;

import dev.axonia.shared.api.error.NotFoundException;

/** {@link NotFoundSwallowGuardTest} over cloud's {@code src/main/java}, which swallows no {@link NotFoundException}. */
class CloudNotFoundSwallowGuardTest extends NotFoundSwallowGuardTest {

    @Override
    protected Set<String> knownUnfixed() {

        return Set.of();
    }
}
