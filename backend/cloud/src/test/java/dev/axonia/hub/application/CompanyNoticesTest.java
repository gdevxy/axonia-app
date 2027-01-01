package dev.axonia.hub.application;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.departure.application.MemberRemovals;
import dev.axonia.hub.domain.HubVisibility;

import static org.assertj.core.api.Assertions.assertThat;

/** Who is told that a community belongs to a company now, and for how long. */
class CompanyNoticesTest extends ConversionTestSupport {

    @Autowired
    private CompanyNotices notices;

    @Autowired
    private MemberRemovals removals;

    @Test
    void everybodyWhoStaysSeesItOnce() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        var community = communityName(id);
        convert(id);

        // when / then
        signInTo(id, ALICE);
        assertThat(notices.mine()).contains(new CompanyNotice(community, NORTHWIND));
        assertThat(notices.mine()).isPresent();
        notices.seen();
        assertThat(notices.mine()).isEmpty();
        notices.seen();
        signInTo(id, BOB);
        assertThat(notices.mine()).contains(new CompanyNotice(community, NORTHWIND));
    }

    @Test
    void theOwnerWhoConvertedDoesNot() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);

        // when
        convert(id);

        // then
        assertThat(notices.mine()).isEmpty();
    }

    @Test
    void somebodyWhoJoinsLaterDoesNot() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        convert(id);
        var code = invites.linkOrNew().code();

        // when
        signInTo(null, "departure-carol");
        acceptance.accept(code, null);

        // then
        signInTo(id, "departure-carol");
        assertThat(notices.mine()).isEmpty();
    }

    @Test
    void nobodyIsToldAnythingInACommunityOrAnotherCompany() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        convert(id);
        var other = hubWithAlice(HubVisibility.PRIVATE);

        // when / then
        signInTo(other, ALICE);
        assertThat(notices.mine()).isEmpty();
        notices.seen();
        assertThat(noticesOf(id, ALICE)).isOne();
    }

    @Test
    void whoeverIsOutHasNothingLeftToBeTold() throws SQLException {

        // given
        var id = communityOfThree(HubVisibility.PRIVATE);
        convert(id);

        // when
        removals.remove(ALICE, false);
        signInTo(id, BOB);
        removals.leave();

        // then
        assertThat(noticesOf(id, ALICE)).isZero();
        assertThat(noticesOf(id, BOB)).isZero();
    }
}
