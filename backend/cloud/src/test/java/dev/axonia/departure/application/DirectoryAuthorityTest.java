package dev.axonia.departure.application;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import dev.axonia.departure.domain.MembershipState;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

/** Whose word counts about a membership: the directory's while it has a key, and an Owner's otherwise. */
class DirectoryAuthorityTest extends DirectoryTestSupport {

    private enum SilentPush {

        ATTRIBUTE_ONLY_PATCH(HttpMethod.PATCH, """
                {"schemas":["urn:ietf:params:scim:api:messages:2.0:PatchOp"],
                 "Operations":[{"op":"replace","path":"displayName","value":"Bob Lee"}]}
                """), PUT_WITHOUT_ACTIVE(HttpMethod.PUT, """
                {"userName":"%1$s@example.test","externalId":"directory-%1$s","displayName":"Bob Lee"}
                """.formatted(BOB));

        private final HttpMethod method;
        private final String body;

        SilentPush(HttpMethod method, String body) {

            this.method = method;
            this.body = body;
        }
    }

    @Autowired
    private IdentityCatchUpSweep sweep;

    @ParameterizedTest
    @EnumSource
    void somebodyWhoLeftStaysSoThroughAPushThatSaysNothingAboutActive(SilentPush push) throws SQLException {

        // given
        member(company, BOB);
        signInTo(company, BOB);
        removals.leave();
        managed(BOB);

        // when
        assertThat(scim(push.method, "/" + scimIdOf(BOB), push.body)).hasStatus(200);

        // then
        assertThat(departures(company, BOB, "LEFT")).isOne();
        anOwnerLetsBobBackInFrom(MembershipState.LEFT);
    }

    @ParameterizedTest
    @EnumSource
    void somebodyRemovedStaysSoThroughAPushThatSaysNothingAboutActive(SilentPush push) throws SQLException {

        // given
        bobIsRemoved();

        // when
        assertThat(scim(push.method, "/" + scimIdOf(BOB), push.body)).hasStatus(200);

        // then
        assertThat(departures(company, BOB, "REMOVED")).isOne();
        anOwnerLetsBobBackInFrom(MembershipState.REMOVED);
    }

    @Test
    void somebodyRemovedWhomTheDirectorySwitchesOffComesBackOnceItSwitchesThemOn() throws SQLException {

        // given
        bobIsRemoved();
        switched(BOB, false);
        signInTo(company, OLIVIA);
        assertRefused(() -> removals.letBackIn(BOB));

        // when
        switched(BOB, true);

        // then
        assertThat(departures(company, BOB, "REMOVED")).isOne();
        anOwnerLetsBobBackInFrom(MembershipState.REMOVED);
    }

    @Test
    void anOwnerDecidesOnceTheDirectoryHasNoKeyLeft() throws SQLException {

        // given
        switched(ALICE, false);
        signInTo(company, OLIVIA);
        assertThat(removals.standingOf(ALICE).directoryManaged()).isTrue();
        disconnectDirectory();
        var standing = removals.standingOf(ALICE);
        assertThat(standing.state()).isEqualTo(MembershipState.SWITCHED_OFF);
        assertThat(standing.directoryManaged()).isFalse();

        // when
        removals.letBackIn(ALICE);

        // then
        assertThat(me(ALICE)).hasStatus(200);
        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);
        assertThat(departures(company, ALICE, "REMOVED")).isOne();
    }

    @Test
    void anOwnersRemovalKeepsWhatTheDirectorySaid() throws SQLException {

        // given
        switched(ALICE, false);
        disconnectDirectory();
        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);
        connectDirectory();
        assertThat(departures(company, ALICE, "REMOVED")).isOne();
        assertRefused(() -> removals.letBackIn(ALICE));

        // when
        switched(ALICE, true);

        // then
        signInTo(company, OLIVIA);
        removals.letBackIn(ALICE);
        assertThat(me(ALICE)).hasStatus(200);
    }

    @Test
    void aKeyThatHasRunOutDecidesNothing() throws SQLException {

        // given
        off(ALICE);
        asOwner("UPDATE scim_token SET expires_at = '%s' WHERE organization_id = '%s'"
                .formatted(Instant.now().minus(Duration.ofDays(1)), company));
        signInTo(company, OLIVIA);

        // when
        removals.letBackIn(ALICE);

        // then
        assertThat(me(ALICE)).hasStatus(200);
    }

    /** An instance that records no departures switches only the profile on. */
    @Test
    void somebodySwitchedOnWithoutARecordOfItIsBroughtBackLater() throws SQLException {

        // given
        switched(ALICE, false);
        asOwner("UPDATE identity_user SET active = true WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(company, ALICE));
        assertThat(me(ALICE)).hasStatus(403);

        // when
        sweep.tick();

        // then
        assertThat(rows("organization_departure", "subject", company, ALICE)).isZero();
        verify(identityOrganizations).addMember("kc-org", ALICE);
        assertThat(me(ALICE)).hasStatus(200);
    }

    @Test
    void theLaterPassLeavesEverybodyElseOut() throws SQLException {

        // given
        switched(ALICE, false);
        bobIsRemoved();
        asOwner("UPDATE identity_user SET active = true WHERE organization_id = '%s' AND user_id = '%s'"
                .formatted(company, BOB));

        // when
        sweep.tick();

        // then
        assertThat(departures(company, ALICE, "DIRECTORY")).isOne();
        assertThat(departures(company, BOB, "REMOVED")).isOne();
    }

    private void disconnectDirectory() throws SQLException {

        asOwner("UPDATE scim_token SET revoked_at = now() WHERE organization_id = '%s'".formatted(company));
    }

    private void bobIsRemoved() throws SQLException {

        member(company, BOB);
        signInTo(company, OLIVIA);
        removals.remove(BOB, false);
        managed(BOB);
    }

    private void anOwnerLetsBobBackInFrom(MembershipState state) {

        signInTo(company, OLIVIA);
        assertThat(removals.standingOf(BOB).state()).isEqualTo(state);
        removals.letBackIn(BOB);
        assertThat(removals.standingOf(BOB).state()).isEqualTo(MembershipState.PRESENT);
        assertThat(me(BOB)).hasStatus(200);
    }
}
