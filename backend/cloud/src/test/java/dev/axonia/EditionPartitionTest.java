package dev.axonia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The two sides of the reactor hold disjoint top-level packages. An open build unit holding a package named after a
 * closed module would publish it under a name the hosted edition reserves, and this build unit holding an open package
 * would keep open code out of the edition that needs it. Read from the source trees rather than from compiled classes,
 * so an empty package directory planted for later counts too.
 */
class EditionPartitionTest {

    private static final List<String> OPEN_SOURCE_ROOTS = List.of("backend/core/src/main/java",
            "backend/core/src/test/java", "backend/selfhosted-app/src/main/java",
            "backend/selfhosted-app/src/test/java");

    private static final String CLOSED_SOURCE_ROOT = "backend/cloud/src/main/java";

    private static final String LAUNCHER = "AxoniaApplication.java";

    @Test
    void noOpenBuildUnitHoldsAPackageNamedAfterAClosedModule() {

        assertThat(entriesOf("backend/core/src/main/java")).as("the scan reads core's root package")
                .contains("communication");
        assertThat(OPEN_SOURCE_ROOTS).allSatisfy(root -> assertThat(entriesOf(root))
                .as("top-level entries of " + root + "/dev/axonia").doesNotContainAnyElementsOf(ClosedModules.NAMES));
    }

    @Test
    void theCloudHoldsTheClosedModulesAndItsLauncherOnly() {

        var expected = new TreeSet<>(ClosedModules.NAMES);
        expected.add(LAUNCHER);

        assertThat(entriesOf(CLOSED_SOURCE_ROOT))
                .as("top-level entries of " + CLOSED_SOURCE_ROOT + "/dev/axonia: an open package here never ships in "
                        + "the open edition, and a new closed module must join ClosedModules.NAMES")
                .isEqualTo(expected);
    }

    private static Set<String> entriesOf(String sourceRoot) {

        try (Stream<Path> entries = Files.list(RepositoryRoot.file(sourceRoot + "/dev/axonia"))) {
            return entries.map(Path::getFileName).map(Path::toString).filter(name -> !name.startsWith("."))
                    .collect(Collectors.toCollection(TreeSet::new));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
