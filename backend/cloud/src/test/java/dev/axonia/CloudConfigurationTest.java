package dev.axonia;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/** Each key of the Cloud configuration comes from the file that declares it, and a profile file still wins. */
class CloudConfigurationTest {

    // Read from disk, since the test application-DEV.properties shadows the main one on the classpath.
    private static final String MAIN_RESOURCES = "src/main/resources/";

    private static final String TEST_DEV = "src/test/resources/application-DEV.properties";

    private static final String APPLICATION = "application.properties";

    private static final String CORE = "axonia-core.properties";

    private static final String CORE_TEST = "axonia-core-test.properties";

    private static final List<String> CLOSED_PREFIXES = List.of("axonia.idp.keycloak.", "axonia.support.",
            "axonia.identity.email-domain-release.", "axonia.identity.membership-steps.",
            "axonia.identity.organization-removal.", "axonia.identity.session-device.", "axonia.identity.sso-watch.",
            "axonia.identity.succession-retention.", "axonia.identity.platform-account-backfill.",
            "spring.flyway.placeholders.backoffice-read-password", "spring.mail.", "axonia.communication.from",
            "axonia.spaces.");

    private static final String IMPORT = "spring.config.import";

    private static final String LOCATIONS = "spring.flyway.locations";

    // Settings each edition's application states for itself, so no core file may carry them.
    private static final Set<String> EDITION_KEYS = Set.of(LOCATIONS);

    private static final Pattern FILE_NAME = Pattern.compile("\\[(?:[^\\]]*/)?([^/\\]]+)]");

    @ParameterizedTest
    @ValueSource(strings = {"", "DEV", "PROD"})
    void everyKeyComesFromTheFileThatDeclaresIt(String profile) throws IOException {

        // given
        var expected = new LinkedHashMap<String, String>();
        keysOf(classpath(CORE)).forEach(key -> expected.put(key, CORE));
        keysOf(mainFile(APPLICATION)).forEach(key -> expected.put(key, APPLICATION));
        if (!profile.isEmpty()) {
            var profileFile = "application-" + profile + ".properties";
            keysOf(mainFile(profileFile)).forEach(key -> expected.put(key, profileFile));
        }

        // when
        var environment = environmentFor(profile);
        var actual = expected.keySet().stream()
                .collect(Collectors.toMap(key -> key, key -> firstFileDeclaring(environment, key)));

        // then
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void theProductionProfileSetsTheEdgeGate() {

        // when
        var environment = environmentFor("PROD");

        // then
        assertThat(firstFileDeclaring(environment, "axonia.edge.gate-enabled"))
                .isEqualTo("application-PROD.properties");
        assertThat(firstFileDeclaring(environment, "axonia.edge.shared-secrets"))
                .isEqualTo("application-PROD.properties");
        assertThat(environment.getProperty("axonia.edge.gate-enabled")).isEqualTo("true");
    }

    @Test
    void theCloudNamesItsOwnMailServer() throws IOException {

        // when
        var application = keysOf(mainFile(APPLICATION));

        // then
        assertThat(application).contains("spring.mail.host", "spring.mail.port", "axonia.communication.from");
    }

    @Test
    void applicationAndCoreShareNoKey() throws IOException {

        // when
        var application = keysOf(mainFile(APPLICATION));
        var core = keysOf(classpath(CORE));

        // then
        assertThat(application).doesNotContainAnyElementsOf(core);
    }

    @Test
    void theTestProfileAndItsCoreImportShareNoKey() throws IOException {

        // when
        var testProfile = keysOf(Files.newInputStream(Path.of(TEST_DEV)));
        var coreTest = keysOf(classpath(CORE_TEST));

        // then
        assertThat(testProfile).doesNotContainAnyElementsOf(coreTest);
    }

    @Test
    void noCoreKeyIsClosed() throws IOException {

        // when
        var core = keysOf(classpath(CORE));
        core.addAll(keysOf(classpath(CORE_TEST)));

        // then
        assertThat(core).isNotEmpty().noneMatch(CloudConfigurationTest::isClosed);
    }

    @Test
    void everyKeyTheCoreFilesLeaveOutIsClosed() throws IOException {

        // when
        var cloudOnly = keysOf(mainFile(APPLICATION));
        cloudOnly.addAll(keysOf(Files.newInputStream(Path.of(TEST_DEV))));
        cloudOnly.remove(IMPORT);
        cloudOnly.removeAll(EDITION_KEYS);

        // then
        assertThat(cloudOnly).isNotEmpty().allMatch(CloudConfigurationTest::isClosed);
    }

    /** In any spelling, an indexed one included, since a core file would set the chain of both editions. */
    @Test
    void noCoreFileNamesAMigrationChain() throws IOException {

        // when
        var core = keysOf(classpath(CORE));
        core.addAll(keysOf(classpath(CORE_TEST)));

        // then
        assertThat(core).noneMatch(key -> EDITION_KEYS.stream().anyMatch(key::startsWith));
    }

    /**
     * What Spring binds, not what a file says: an indexed key, a file imported from another one, or a profile file all
     * reach the bound list the same way Flyway's auto-configuration does.
     */
    @ParameterizedTest
    @ValueSource(strings = {"", "DEV", "PROD"})
    void everyProfileMigratesTheCloudsChainAndRefusesAMissingFolder(String profile) {

        // given
        var chain = new ArrayList<>(List.of(CloudMigrationChain.CLOUD.locationsProperty().split(",")));
        if ("DEV".equals(profile)) {
            chain.add("classpath:db/devseed");
        }

        // when
        var binder = Binder.get(environmentFor(profile));

        // then
        assertThat(binder.bind(LOCATIONS, Bindable.listOf(String.class)).get()).isEqualTo(chain);
        assertThat(binder.bind("spring.flyway.fail-on-missing-locations", Boolean.class).get()).isTrue();
    }

    private static boolean isClosed(String key) {

        return CLOSED_PREFIXES.stream().anyMatch(key::startsWith);
    }

    private static ConfigurableEnvironment environmentFor(String profile) {

        try (var context = new GenericApplicationContext()) {
            var environment = context.getEnvironment();
            environment.getPropertySources().addFirst(new MapPropertySource("cloud-configuration-test",
                    Map.<String, Object>of("spring.config.location", "file:" + MAIN_RESOURCES)));
            if (!profile.isEmpty()) {
                environment.setActiveProfiles(profile);
            }
            new ConfigDataApplicationContextInitializer().initialize(context);
            return environment;
        }
    }

    private static String firstFileDeclaring(ConfigurableEnvironment environment, String key) {

        return StreamSupport.stream(environment.getPropertySources().spliterator(), false)
                .filter(source -> source.getName().startsWith("Config resource"))
                .filter(source -> source.containsProperty(key)).map(PropertySource::getName).findFirst()
                .map(name -> FILE_NAME.matcher(name).results().findFirst().orElseThrow().group(1)).orElse("none");
    }

    private static InputStream mainFile(String name) throws IOException {

        return Files.newInputStream(Path.of(MAIN_RESOURCES, name));
    }

    private static InputStream classpath(String name) throws IOException {

        return new ClassPathResource(name).getInputStream();
    }

    private static Set<String> keysOf(InputStream properties) throws IOException {

        try (properties) {
            var loaded = new Properties();
            loaded.load(properties);
            return new HashSet<>(loaded.stringPropertyNames());
        }
    }
}
