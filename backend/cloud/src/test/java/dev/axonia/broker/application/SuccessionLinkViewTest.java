package dev.axonia.broker.application;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.domain.SuccessionLinkRecord;
import dev.axonia.broker.domain.SuccessionMatchedBy;
import dev.axonia.identity.api.UserDirectory.DirectoryUser;
import dev.axonia.identity.api.UserDirectory.MemberStatus;

import static org.assertj.core.api.Assertions.assertThat;

class SuccessionLinkViewTest {

    private static SuccessionLinkRecord row() {

        return SuccessionLinkRecord.builder().userId("sub-1").matchedAddress("d.okafor@acme-legacy.com")
                .matchedBy(SuccessionMatchedBy.REWRITTEN_ADDRESS.name()).linkedAt(Instant.parse("2026-10-02T09:11:00Z"))
                .build();
    }

    @Test
    void carriesTheMemberBehindTheSubject() {

        var member = new DirectoryUser("sub-1", "Jane Okafor", "j.okafor@acme-group.com", null, null,
                MemberStatus.PRESENT);

        var view = SuccessionLinkView.of(row(), member);

        assertThat(view.displayName()).isEqualTo("Jane Okafor");
        assertThat(view.currentAddress()).isEqualTo("j.okafor@acme-group.com");
        assertThat(view.matchedAddress()).isEqualTo("d.okafor@acme-legacy.com");
    }

    @Test
    void aSubjectThatDoesNotResolveStillListsUnderTheAddressItMatched() {

        var erased = new DirectoryUser("sub-1", DirectoryUser.DELETED_MEMBER_LABEL, null, null, null,
                MemberStatus.ERASED);

        var view = SuccessionLinkView.of(row(), erased);

        assertThat(view.displayName()).isNull();
        assertThat(view.currentAddress()).isNull();
        assertThat(view.matchedAddress()).isEqualTo("d.okafor@acme-legacy.com");
        assertThat(view.userId()).isEqualTo("sub-1");
    }
}
