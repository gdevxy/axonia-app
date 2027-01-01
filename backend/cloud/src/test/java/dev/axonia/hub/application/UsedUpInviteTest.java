package dev.axonia.hub.application;

import java.sql.SQLException;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestClientException;

import dev.axonia.departure.application.MemberRemovals;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/** A community's link that is used up, and not revoked or expired, still answers its members and nobody else. */
class UsedUpInviteTest extends CompanyTestSupport {

    @Autowired
    private MemberRemovals removals;

    private String hub;

    private String code;

    @BeforeEach
    void aLinkForOnePerson() throws SQLException {

        hub = hub(HubVisibility.PRIVATE);
        signInTo(hub, OLIVIA);
        code = inviteService.create(hub, new CreateInviteRequest(null, 1)).code();
        signInTo(null, ALICE);
    }

    @Test
    void whoeverItLetInCompletesTheIdentityStepByAcceptingAgain() throws SQLException {

        // given
        doThrow(new RestClientException("no answer")).when(identityOrganizations).addMember(any(), eq(ALICE));
        assertThatThrownBy(() -> acceptance.accept(code, null)).isInstanceOf(RestClientException.class);
        doNothing().when(identityOrganizations).addMember(any(), eq(ALICE));
        clearInvocations(identityOrganizations);

        // when
        assertThatThrownBy(() -> acceptance.accept(code, null)).isInstanceOf(ConflictException.class).extracting("code")
                .isEqualTo("ALREADY_MEMBER");

        // then
        verify(identityOrganizations).addMember("kc-org", ALICE);
        assertThat(countAsOwner("SELECT use_count FROM community_invite WHERE code = '%s'".formatted(code))).isOne();
    }

    @Test
    void itsPreviewAnswersAMemberLikeAnUnknownLink() {

        // given
        acceptance.accept(code, null);

        // when / then
        assertUnknown(() -> inviteService.preview(code, null));
    }

    @Test
    void aStrangerGetsTheAnswerOfAnUnknownLink() {

        // given
        acceptance.accept(code, null);
        signInTo(null, BOB);

        // when / then
        assertUnknown(() -> acceptance.accept(code, null));
    }

    @Test
    void aRemovedPersonGetsTheAnswerOfAnUnknownLink() {

        // given
        acceptance.accept(code, null);
        signInTo(hub, OLIVIA);
        removals.remove(ALICE, false);
        signInTo(null, ALICE);

        // when / then
        assertUnknown(() -> acceptance.accept(code, null));
    }

    @Test
    void somebodySwitchedOffGetsTheAnswerOfAnUnknownLink() throws SQLException {

        // given
        acceptance.accept(code, null);
        profile(hub, ALICE);
        asOwner("UPDATE identity_user SET active = false WHERE organization_id = '%s' AND user_id = '%s'".formatted(hub,
                ALICE));

        // when / then
        assertUnknown(() -> acceptance.accept(code, null));
    }

    @Test
    void aMemberGetsNowhereByALinkThatIsRevokedOrExpired() throws SQLException {

        // given
        acceptance.accept(code, null);
        asOwner("UPDATE community_invite SET revoked_at = now() WHERE code = '%s'".formatted(code));
        assertUnknown(() -> acceptance.accept(code, null));
        asOwner("UPDATE community_invite SET revoked_at = NULL, expires_at = now() - interval '1 day' WHERE code = '%s'"
                .formatted(code));

        // when / then
        assertUnknown(() -> acceptance.accept(code, null));
    }

    private static void assertUnknown(ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(NotFoundException.class).hasMessage("Invite not found");
    }
}
