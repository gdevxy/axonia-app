package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.community.application.CommunityService;
import dev.axonia.community.application.CreateCommunityRequest;
import dev.axonia.community.application.MembershipService;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.application.UserService;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What a request writes that was let in before the membership ended and runs on after it. */
class RequestInFlightTest extends DepartureTestSupport {

    @Autowired
    private MemberRemovals removals;

    @Autowired
    private MembershipService membershipService;

    @Autowired
    private CommunityService communityService;

    @Autowired
    private UserService userService;

    @Autowired
    private UserDirectory userDirectory;

    @Test
    void joiningACommunityLeavesNoRowBehind() throws SQLException {

        // given
        var company = companyWithoutAlice();

        // when / then
        assertThatThrownBy(() -> membershipService.join(company)).isInstanceOf(ForbiddenException.class)
                .extracting("code").isEqualTo("membership_ended");
        assertThat(communities(company, ALICE)).isZero();
    }

    /** The binding stands for the permission the request had already been granted when the membership ended. */
    @Test
    void foundingACommunityLeavesNoRowBehind() throws SQLException {

        // given
        var company = companyWithoutAlice();
        owner(company, ALICE);
        var kind = countAsOwner("SELECT min(id) FROM community_kind WHERE organization_id = '%s'".formatted(company));

        // when / then
        assertThatThrownBy(() -> communityService.create(new CreateCommunityRequest("Late Guild", kind, null)))
                .isInstanceOf(ForbiddenException.class).extracting("code").isEqualTo("membership_ended");
        assertThat(communities(company, ALICE)).isZero();
    }

    @Test
    void aFirstVisitBringsNoProfileBack() throws SQLException {

        // given
        var company = companyWithoutAlice();
        asOwner("DELETE FROM identity_user WHERE organization_id = '%s' AND user_id = '%s'".formatted(company, ALICE));
        var claims = IdentityClaims.builder().organizationId(company).userId(ALICE).displayName("Alice").build();

        // when / then
        assertThatThrownBy(() -> userService.provision(claims)).isInstanceOf(ForbiddenException.class);
        assertThat(rows("identity_user", "user_id", company, ALICE)).isZero();
    }

    @Test
    void aDirectoryTurningTheProfileOnBringsNoMailBack() throws SQLException {

        // given
        var company = companyWithoutAlice();

        // when
        asOwner("UPDATE identity_user SET active = true WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(company, ALICE));

        // then
        OrganizationScope.runAs(company, () -> {
            assertThat(userDirectory.presentOf(company, List.of(ALICE, OLIVIA))).containsExactly(OLIVIA);
            assertThat(userDirectory.presentUserIds(company)).containsExactly(OLIVIA);
        });
    }

    private String companyWithoutAlice() throws SQLException {

        var company = company();
        member(company, ALICE);
        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);
        signInTo(company, ALICE);
        return company;
    }
}
