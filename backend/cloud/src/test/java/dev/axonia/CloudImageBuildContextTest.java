package dev.axonia;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code backend/Dockerfile} builds what Railway deploys, and nothing but this guard checks before a deploy that what
 * it copies is enough: {@link DockerfileBuildContext} says why.
 */
class CloudImageBuildContextTest {

    private static final String DOCKERFILE = "backend/Dockerfile";

    @Test
    void everyPathThePackagedBuildReadsIsCopiedIntoTheImage() throws Exception {

        assertThat(DockerfileBuildContext.violations(DOCKERFILE)).as(
                "%s runs `package -DskipTests` on what it copies, so these reach for files the image does not have. Either copy the path in %s, or - if nothing but the test suite consumes it - give the execution <skip>${skipTests}</skip>.",
                DOCKERFILE, DOCKERFILE).isEmpty();
    }

    /** The one reference the real reactor makes outside the image, so the real-file case above is not vacuous. */
    @Test
    void reads_theReactorBuildsTheKeycloakExtensionOnlyWhenTestsRun() throws Exception {

        // when
        var actual = DockerfileBuildContext.reads(DockerfileBuildContext.reactor());

        // then
        assertThat(actual).contains(new DockerfileBuildContext.Read("cloud/pom.xml",
                "exec-maven-plugin execution build-keycloak-extension", "keycloak/extension/pom.xml", true));
    }

    /** Both applications repackage, so the runtime stage must name the one its build selected. */
    @Test
    void jarsPackagedBy_theReactorRepackagesBothApplications() throws Exception {

        // when
        var actual = DockerfileBuildContext.jarsPackagedBy(DockerfileBuildContext.reactor());

        // then
        assertThat(actual).containsExactlyInAnyOrder("cloud/target/axonia-cloud-1.0-SNAPSHOT.jar",
                "selfhosted-app/target/axonia-selfhosted-1.0-SNAPSHOT.jar");
    }

    @Test
    void runsTheCloudApplicationsJar() throws Exception {

        assertThat(DockerfileBuildContext.jarsTheBuildWrites(DOCKERFILE))
                .containsExactly("cloud/target/axonia-cloud-1.0-SNAPSHOT.jar");
    }
}
