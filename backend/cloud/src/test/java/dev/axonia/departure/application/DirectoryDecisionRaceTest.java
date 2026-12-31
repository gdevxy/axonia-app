package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.identity.application.scim.ScimPatchOperation;
import dev.axonia.identity.application.scim.ScimPatchRequest;
import dev.axonia.identity.application.scim.ScimPrincipal;
import dev.axonia.identity.application.scim.ScimUserService;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

/** Off and on at the same moment. Whichever comes last, the profile, the record and the identity provider agree. */
class DirectoryDecisionRaceTest extends DepartureTestSupport {

    @Autowired
    private ScimUserService scimUsers;

    @RepeatedTest(5)
    void theIdentityProviderHoldsWhatTheLastDecisionSaid() throws Exception {

        // given
        var company = company();
        member(company, ALICE);
        asOwner("UPDATE identity_user SET external_id = 'directory-alice', scim_id = 'race-%1$s' WHERE organization_id "
                .formatted(company) + "= '%s' AND user_id = '%s'".formatted(company, ALICE));
        var told = new CopyOnWriteArrayList<>(List.of("add"));
        doAnswer(_ -> told.add("remove")).when(identityOrganizations).removeMember(company, ALICE);
        doAnswer(_ -> told.add("add")).when(identityOrganizations).addMember(any(), eq(ALICE));

        // when
        var start = new CyclicBarrier(2);
        try (var threads = Executors.newFixedThreadPool(2)) {
            var decisions = List.of(false, true).stream().map(active -> threads.submit(() -> {
                start.await(30, TimeUnit.SECONDS);
                decide(company, active);
                return active;
            })).toList();
            for (var decision : decisions) {
                decision.get(60, TimeUnit.SECONDS);
            }
        }

        // then
        assertThat(told.getLast()).isEqualTo(active(company, ALICE) ? "add" : "remove");
        assertThat(departures(company, ALICE, "DIRECTORY")).isEqualTo(active(company, ALICE) ? 0 : 1);
        assertThat(pending(company)).isZero();
    }

    private void decide(String company, boolean active) {

        OrganizationScope.runAs(company, () -> scimUsers.patch(new ScimPrincipal(company), "race-" + company,
                ScimPatchRequest.of(List.of(new ScimPatchOperation("replace", "active", active)))));
    }

    private static long pending(String company) throws SQLException {

        return countAsOwner("SELECT (SELECT count(*) FROM organization_return WHERE organization_id = '%1$s') + "
                .formatted(company)
                + "(SELECT count(*) FROM organization_departure WHERE organization_id = '%s' AND identity_pending)"
                        .formatted(company));
    }
}
