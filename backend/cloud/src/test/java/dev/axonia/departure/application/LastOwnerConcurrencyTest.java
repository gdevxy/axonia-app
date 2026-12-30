package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.access.application.RoleBindingService;
import dev.axonia.shared.api.error.ConflictException;

import static org.assertj.core.api.Assertions.assertThat;

/** Two Owners going at the same moment, each on a connection of their own. Exactly one of them may. */
class LastOwnerConcurrencyTest extends DepartureTestSupport {

    private static final int ROUNDS = 5;

    @Autowired
    private MemberRemovals removals;

    @Autowired
    private RoleBindingService roleBindings;

    @RepeatedTest(ROUNDS)
    void twoOwnersRemovingEachOtherLeaveOne() throws Exception {

        // given
        var company = companyOfTwoOwners();

        // when
        var refused = racing(as(company, OLIVIA, () -> removals.remove(BOB, false)),
                as(company, BOB, () -> removals.remove(OLIVIA, false)));

        // then
        assertThat(refused).isOne();
        assertThat(ownersOf(company, OLIVIA, BOB)).hasSize(1);
    }

    @RepeatedTest(ROUNDS)
    void twoOwnersLeavingLeaveOne() throws Exception {

        // given
        var company = companyOfTwoOwners();

        // when
        var refused = racing(as(company, OLIVIA, removals::leave), as(company, BOB, removals::leave));

        // then
        assertThat(refused).isOne();
        assertThat(ownersOf(company, OLIVIA, BOB)).hasSize(1);
    }

    @RepeatedTest(ROUNDS)
    void revokingRacesLeavingAndOneOwnerStays() throws Exception {

        // given
        var company = companyOfTwoOwners();
        var bobsOwnership = countAsOwner(
                "SELECT id FROM role_binding WHERE organization_id = '%s' AND subject_id = '%s'".formatted(company,
                        BOB));

        // when
        var refused = racing(as(company, OLIVIA, removals::leave),
                as(company, BOB, () -> roleBindings.delete(bobsOwnership)));

        // then
        assertThat(refused).isOne();
        assertThat(ownersOf(company, OLIVIA, BOB)).hasSize(1);
    }

    private String companyOfTwoOwners() throws SQLException {

        var company = company();
        profile(company, BOB);
        owner(company, BOB);
        return company;
    }

    /** True when the action was refused because its Owner had become the last one. */
    private static Callable<Boolean> as(String organizationId, String subject, Runnable action) {

        return () -> {
            signInTo(organizationId, subject);
            try {
                action.run();
                return false;
            } catch (ConflictException refused) {
                assertThat(refused.getCode()).isEqualTo("last_owner");
                return true;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
    }

    private static long racing(Callable<Boolean> one, Callable<Boolean> other) throws Exception {

        var start = new CyclicBarrier(2);
        try (var threads = Executors.newFixedThreadPool(2)) {
            var outcomes = List.of(one, other).stream().map(action -> threads.submit(() -> {
                start.await(30, TimeUnit.SECONDS);
                return action.call();
            })).toList();
            var refused = 0;
            for (var outcome : outcomes) {
                if (outcome.get(60, TimeUnit.SECONDS)) {
                    refused++;
                }
            }
            return refused;
        }
    }
}
