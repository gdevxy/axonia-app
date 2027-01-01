package dev.axonia.hub.application;

import java.sql.SQLException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static java.util.concurrent.CompletableFuture.runAsync;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Communities Olivia turns into Northwind. */
abstract class ConversionTestSupport extends CompanyTestSupport {

    protected static final String NORTHWIND = "Northwind";

    @Autowired
    protected CommunityConversion conversion;

    /** Olivia's, with Alice and Bob in it. */
    protected String communityOfThree(HubVisibility visibility) throws SQLException {

        var id = hubWithAlice(visibility);
        member(id, BOB);
        asOwner("UPDATE hub_card SET member_count = 3 WHERE organization_id = '%s'".formatted(id));
        signInTo(id, OLIVIA);
        return id;
    }

    protected Set<String> membersSeen(String id) {

        return conversion.preview(id).members().stream().map(CommunityMember::userId).collect(Collectors.toSet());
    }

    protected OpenedCompany convert(String id, String... removed) {

        return convertSeeing(id, membersSeen(id), removed);
    }

    protected OpenedCompany convertSeeing(String id, Collection<String> seen, String... removed) {

        signInTo(id, OLIVIA);
        return conversion.convert(id, new ConversionRequest(NORTHWIND, Set.copyOf(seen), Set.of(removed)));
    }

    protected Long kindIn(String id) {

        return OrganizationScope.runAs(id,
                () -> jdbc.queryForObject("SELECT min(id) FROM community_kind WHERE organization_id = :id",
                        Map.of("id", id), Long.class));
    }

    protected static boolean isACompanyNamedNorthwind(String id) throws SQLException {

        return countAsOwner(
                ("SELECT count(*) FROM organization WHERE id = '%s' AND kind = 'ENTERPRISE' " + "AND name = '%s'")
                        .formatted(id, NORTHWIND)) == 1;
    }

    protected static boolean isACommunity(String id) throws SQLException {

        return countAsOwner("SELECT count(*) FROM organization o JOIN hub_card c ON c.organization_id = o.id "
                + "WHERE o.id = '%s' AND o.kind = 'HUB'".formatted(id)) == 1;
    }

    protected static long noticesOf(String id, String subject) throws SQLException {

        return rows("company_space_notice", "subject", id, subject);
    }

    protected String communityName(String id) {

        return OrganizationScope.runAs(id, () -> jdbc.queryForObject("SELECT name FROM communities WHERE slug = :id",
                Map.of("id", id), String.class));
    }

    protected static void awaitSomebodyWaiting() {

        awaitWaiting(1);
    }

    protected static void awaitWaiting(int atLeast) {

        await().atMost(30, TimeUnit.SECONDS).until(() -> countAsOwner("SELECT count(*) FROM pg_stat_activity "
                + "WHERE datname = current_database() AND wait_event_type = 'Lock'") >= atLeast);
    }

    protected static void settled(CompletableFuture<Void> running) {

        await().atMost(60, TimeUnit.SECONDS).until(running::isDone);
    }

    protected static CompletableFuture<Void> elsewhere(String subject, String id, Runnable action) {

        return runAsync(() -> {
            signInTo(id, subject);
            try {
                action.run();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    protected static Throwable failureOf(CompletableFuture<Void> running) {

        assertThat(running).isCompletedExceptionally();
        try {
            running.join();
            return null;
        } catch (CompletionException ex) {
            return ex.getCause();
        }
    }
}
