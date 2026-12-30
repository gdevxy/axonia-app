package dev.axonia;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Holds every place that names a Keycloak version to the Dockerfile's one tag, and refuses a floating tag.
 *
 * <p>
 * Nothing else in the build compares them. A floating tag is what roadmap 0072 corrected:
 * {@code quay.io/keycloak/keycloak:26.6} stopped moving on 2026-06-26 because Keycloak patches only its newest minor,
 * and the pin sat three patch releases behind in silence. A floating tag also lets a developer's cached image lag a
 * freshly pulled production one, so the stack a change is tested against is not the stack it ships to.
 *
 * <p>
 * The Dockerfile names the tag once, in a stage both of its images build on, and {@link SharedKeycloak} reads it from
 * there. {@code backend/compose.yaml} and the extension pom keep a copy of their own only because Dependabot must be
 * able to bump them: its {@code keycloak} multi-ecosystem group moves the Dockerfile, compose.yaml and the pom in one
 * pull request, so a Keycloak release arrives green and the integration suite has already booted it. This test is what
 * catches a group that moved only part of the way, e.g. a Maven artifact published days after the image.
 */
class KeycloakVersionPinTest {

    /**
     * An exact patch, optionally followed by Keycloak's {@code -N} image rebuild suffix ({@code 26.8.1-1} is the first
     * rebuild of the 26.8.1 server, e.g. for a base-image CVE). The suffixed tag is the more exact pin of the two, so
     * it is accepted; what stays refused is a floating minor such as {@code 26.8}.
     */
    private static final Pattern EXACT_PATCH = Pattern.compile("\\d+\\.\\d+\\.\\d+(-\\d+)?");

    /** The image rebuild suffix, which names no Keycloak release and so has no Maven artifact of its own. */
    private static final Pattern REBUILD_SUFFIX = Pattern.compile("-\\d+$");

    /**
     * Every other place the image is named, wherever it sits in whatever file. The tag is captured up to the first
     * quote or whitespace so it can be compared for EQUALITY: an earlier version of this test asserted the file merely
     * contained the Dockerfile's tag, which passes when compose.yaml says {@code 26.7.30} and the Dockerfile says
     * {@code 26.7.3} - the substring is present, the pins disagree, and the gate is green. That was verified to slip
     * through before this was tightened.
     */
    private static final Pattern IMAGE_TAG = Pattern.compile("quay\\.io/keycloak/keycloak:([^\\s\"]+)");

    @Test
    void theDockerfileNamesTheImageOnce() {

        assertThat(dockerfileTags()).hasSize(1);
    }

    @Test
    void thePinIsAnExactPatch() {

        assertThat(dockerfileTags().getFirst()).matches(EXACT_PATCH);
    }

    @Test
    void theLocalStackRunsTheImageProductionRuns() throws IOException {

        assertThat(taggedImagesIn(read("backend/compose.yaml"))).isNotEmpty().containsOnly(dockerfileTags().getFirst());
    }

    /**
     * {@code SharedKeycloak} reads its image from the Dockerfile. A literal tag there would be a pin Dependabot cannot
     * move. Read relative to this module, because {@code SharedKeycloak} always lives in the same module as this test.
     */
    @Test
    void theTestcontainersKeycloakNamesNoTagOfItsOwn() throws IOException {

        assertThat(taggedImagesIn(Files.readString(Path.of("src/test/java/dev/axonia/SharedKeycloak.java")))).isEmpty();
    }

    /**
     * The extension is compiled against Keycloak's SPI and loaded into the Keycloak process. A jar built against a
     * different minor than the server it loads into is the same silent drift this class exists for, with a worse blast
     * radius: it fails at class-load inside a running Keycloak rather than at build time here. The pom names the
     * Keycloak release, so it is compared against the tag without its image rebuild suffix: {@code 26.8.1-1} is still
     * the 26.8.1 server, and only {@code 26.8.1} exists on Maven Central.
     */
    @Test
    void theExtensionCompilesAgainstTheImageProductionRuns() throws IOException {

        var pom = read("backend/keycloak/extension/pom.xml");
        var declared = Pattern.compile("<keycloak\\.version>([^<]+)</keycloak\\.version>").matcher(pom);

        assertThat(declared.find()).as("backend/keycloak/extension/pom.xml declares no keycloak.version").isTrue();
        assertThat(declared.group(1)).isEqualTo(REBUILD_SUFFIX.matcher(dockerfileTags().getFirst()).replaceFirst(""));
    }

    private static List<String> dockerfileTags() {

        return KeycloakImage.dockerfileTags();
    }

    /** Every {@code quay.io/keycloak/keycloak:<tag>} in one file's content, as the tags alone. */
    private static List<String> taggedImagesIn(String content) {

        return IMAGE_TAG.matcher(content).results().map(match -> match.group(1)).toList();
    }

    private static String read(String relativePath) throws IOException {

        return Files.readString(RepositoryRoot.file(relativePath));
    }
}
