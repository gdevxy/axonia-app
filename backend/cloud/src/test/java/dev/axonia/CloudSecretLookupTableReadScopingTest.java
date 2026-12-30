package dev.axonia;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.relational.core.mapping.RelationalMappingContext;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The closed secret lookups, and every table the runtime role may read without an organization in scope, through a
 * {@code USING (true)} policy for {@code SELECT} or {@code ALL} granted to {@code PUBLIC} or {@code axonia_app},
 * accounted for by one of the two halves' allowlists. Every Spring Data repository over such a table is held to an
 * allowlist, not only the one listed for it. Adapters reading those tables through plain JDBC are outside this check.
 */
class CloudSecretLookupTableReadScopingTest extends JdbcTestSupport {

    static final Map<String, Set<String>> ALLOWLISTED_SECRET_LOOKUPS = Map.of(
            "dev.axonia.hub.adapter.out.persistence.CommunityInviteRepository", Set.of("findByCode"),
            "dev.axonia.broker.adapter.out.persistence.ConnectionTestTicketRepository", Set.of("findByTokenHash"));

    // V63 and V155: each is rooted at a person, has no organization column, and is public read by design.
    static final Set<String> NOT_A_SECRET_LOOKUP = Set.of("standing", "person_ring");

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Autowired
    private ListableBeanFactory beans;

    @Autowired
    private RelationalMappingContext mapping;

    @Test
    void everyDeclaredFinderIsOrgScopedOrAnAllowlistedSecretLookup() throws ClassNotFoundException {

        SecretLookupTableReadScopingTest.assertEveryFinderIsOrgScopedOrAllowlisted(ALLOWLISTED_SECRET_LOOKUPS);
    }

    @Test
    void everyTableAnyoneMayReadHasAnAllowlistedRepository() throws ClassNotFoundException {

        // given
        var covered = new TreeSet<>(NOT_A_SECRET_LOOKUP);
        for (var repository : allowlisted().keySet()) {
            covered.add(SecretLookupTableReadScopingTest.tableOf(repository));
        }

        // when
        var readableByAnyone = coverage().readableWithNoOrganizationInScope();

        // then
        assertThat(readableByAnyone)
                .as("tables the runtime role may read with no organization in scope: allowlist the "
                        + "repository that looks each one up, in the half that owns it")
                .containsExactlyInAnyOrderElementsOf(covered);
    }

    @Test
    void everyRepositoryOverATableAnyoneMayReadIsAllowlisted() {

        // given
        var readableByAnyone = coverage().readableWithNoOrganizationInScope();

        // when
        var repositories = coverage().repositories();
        var unlisted = repositories.entrySet().stream()
                .filter(repository -> readableByAnyone.contains(repository.getValue()))
                .filter(repository -> !NOT_A_SECRET_LOOKUP.contains(repository.getValue())).map(Map.Entry::getKey)
                .filter(name -> !allowlisted().containsKey(name)).sorted().toList();

        // then
        assertThat(repositories).as("the scan sees every allowlisted repository")
                .containsKeys(allowlisted().keySet().toArray(String[]::new));
        assertThat(unlisted)
                .as("repositories over a table the runtime role may read with no organization in scope: "
                        + "allowlist each one in its half, so its finders are held to the organization predicate")
                .isEmpty();
    }

    private static Map<String, Set<String>> allowlisted() {

        var both = new HashMap<>(SecretLookupTableReadScopingTest.ALLOWLISTED_SECRET_LOOKUPS);
        both.putAll(ALLOWLISTED_SECRET_LOOKUPS);
        return both;
    }

    private SecretLookupCoverage coverage() {

        return new SecretLookupCoverage(jdbc, beans, mapping);
    }
}
