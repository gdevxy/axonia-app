package dev.axonia.shared.api.personaldata;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.CloudFootprintTestSupport;
import dev.axonia.RepositoryRoot;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The privacy notice cannot silently omit a kind of personal data the platform holds.
 *
 * <p>
 * The manifest at the repository root is the one place the categories are named. This test asserts the backend's half:
 * every category any table declares appears in it. The frontend's half, that the notice carries a section per entry, is
 * asserted by {@code privacy-notice-sections.test.ts}.
 *
 * <p>
 * <strong>The limit, stated rather than implied:</strong> this proves the notice mentions every kind of personal data
 * the database holds. It proves nothing about whether the stated purpose, legal basis, retention period or
 * sub-processor list is accurate. Those are prose a human keeps true, and no gate here covers them.
 */
class DataCategoryManifestTest extends CloudFootprintTestSupport {

    private record ManifestEntry(String section, String title) {
    }

    @Autowired
    private List<PersonalDataFootprint> footprints;

    @Test
    void everyDeclaredCategoryHasASectionInTheManifest() {

        var sections = manifestSections();
        var declared = declaredSections();

        assertThat(declared).allSatisfy(section -> assertThat(sections)
                .as("the privacy notice has no section '%s'. Add it to personal-data-categories.json and write the "
                        + "matching section in frontend/src/cloud/features/legal/content/privacy.mdx", section)
                .contains(section));
    }

    @Test
    void theManifestNamesNoSectionNoTableUses() {

        var declared = declaredSections();
        var manifest = manifestSections();
        var stale = manifest.stream().filter(section -> !declared.contains(section))
                .collect(Collectors.toCollection(java.util.TreeSet::new));

        // Together with everyDeclaredCategoryHasASectionInTheManifest, this pins the manifest's section set to be
        // exactly the categories some table currently declares: that test proves declared is a subset of manifest,
        // this one proves manifest is a subset of declared.
        assertThat(stale).as("personal-data-categories.json names a section no table currently declares under that "
                + "DataCategory. That means the privacy notice has a section describing data the platform no longer "
                + "holds - remove the stale entry from personal-data-categories.json and its matching section from "
                + "frontend/src/cloud/features/legal/content/privacy.mdx").isEmpty();
    }

    private Set<String> declaredSections() {

        return footprints.stream().flatMap(f -> f.tables().stream()).map(TableFootprint::category)
                .map(DataCategory::section).collect(Collectors.toCollection(java.util.TreeSet::new));
    }

    private Set<String> manifestSections() {

        try {
            var manifest = JsonMapper.builder().build().readValue(Files.readString(manifestPath()),
                    ManifestEntry[].class);
            return java.util.Arrays.stream(manifest).map(ManifestEntry::section).collect(Collectors.toSet());
        } catch (IOException | JacksonException e) {
            throw new IllegalStateException("personal-data-categories.json is unreadable", e);
        }
    }

    private static Path manifestPath() {

        return RepositoryRoot.file("personal-data-categories.json");
    }
}
