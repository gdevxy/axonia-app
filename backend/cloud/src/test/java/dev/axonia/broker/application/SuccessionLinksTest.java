package dev.axonia.broker.application;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.SuccessionLinkStore;
import dev.axonia.broker.domain.SsoConnectionRecordMother;
import dev.axonia.broker.domain.SuccessionLinkRecord;
import dev.axonia.broker.domain.SuccessionMatchedBy;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.api.UserDirectory.DirectoryUser;
import dev.axonia.identity.api.UserDirectory.MemberStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** How {@link SuccessionLinks} names the rows {@link SuccessionLinkView} only knows how to shape. */
class SuccessionLinksTest {

    private static final String ORG = "acme";
    private static final Instant LINKED_AT = Instant.parse("2026-10-02T09:11:00Z");

    private final SuccessionLinkStore repository = mock(SuccessionLinkStore.class);
    private final ConnectionRouting routing = mock(ConnectionRouting.class);
    private final MemberIdentityLinks memberIdentityLinks = mock(MemberIdentityLinks.class);
    private final UserDirectory directory = mock(UserDirectory.class);

    private final SuccessionLinks sut = new SuccessionLinks(repository, routing, memberIdentityLinks, directory);

    @Test
    void namesTheResolvedRowAndLeavesTheUnresolvedOneUnnamedInOneRead() {

        // given
        var connection = SsoConnectionRecordMother.any().id(2L).organizationId(ORG).build();
        var resolved = SuccessionLinkRecord.builder().organizationId(ORG).ssoConnectionId(2L).userId("sub-ada")
                .matchedAddress("ada@old.ch").matchedBy(SuccessionMatchedBy.REWRITTEN_ADDRESS.name())
                .linkedAt(LINKED_AT).build();
        var unresolved = SuccessionLinkRecord.builder().organizationId(ORG).ssoConnectionId(2L).userId("sub-ghost")
                .matchedAddress("ghost@old.ch").matchedBy(SuccessionMatchedBy.EXACT_ADDRESS.name()).linkedAt(LINKED_AT)
                .build();
        var search = SuccessionLinkSearch.builder().organizationId(ORG).connectionId(2L).likeQuery("%%").limit(20)
                .offset(0).build();
        when(repository.search(search)).thenReturn(List.of(resolved, unresolved));
        when(repository.countMatching(ORG, 2L, "%%")).thenReturn(2L);
        var ada = new DirectoryUser("sub-ada", "Ada Lovelace", "ada@new.ch", null, null, MemberStatus.PRESENT);
        var ghost = new DirectoryUser("sub-ghost", DirectoryUser.DELETED_MEMBER_LABEL, null, null, null,
                MemberStatus.ERASED);
        when(directory.byIds(ORG, List.of("sub-ada", "sub-ghost"))).thenReturn(List.of(ada, ghost));

        // when
        var views = sut.of(connection, "", 0, 20);

        // then
        assertThat(views.getContent())
                .extracting(SuccessionLinkView::userId, SuccessionLinkView::displayName,
                        SuccessionLinkView::currentAddress)
                .containsExactly(tuple("sub-ada", "Ada Lovelace", "ada@new.ch"), tuple("sub-ghost", null, null));

        // and: one read carries every subject, not one per row
        verify(directory).byIds(ORG, List.of("sub-ada", "sub-ghost"));
        verifyNoMoreInteractions(directory);
    }
}
