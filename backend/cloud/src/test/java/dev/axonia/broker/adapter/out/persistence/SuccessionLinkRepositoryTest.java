package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.JdbcTestSupport;
import dev.axonia.broker.application.SuccessionLinkSearch;
import dev.axonia.broker.domain.SuccessionMatchedBy;
import dev.axonia.identity.adapter.out.persistence.UserEntity;
import dev.axonia.identity.adapter.out.persistence.UserRepository;
import dev.axonia.identity.domain.UserArrival;

import static org.assertj.core.api.Assertions.assertThat;

class SuccessionLinkRepositoryTest extends JdbcTestSupport {

    private static final String ORGANIZATION = "default";
    private static final String OTHER_ORGANIZATION = "globex";
    private static final Instant BASE = Instant.parse("2026-09-11T09:00:00Z");

    @Autowired
    private SuccessionLinkRepository repository;

    @Autowired
    private SsoConnectionRepository connections;

    @Autowired
    private UserRepository users;

    private Long connectionId;

    @BeforeEach
    void setUp() {

        connectionId = connections.save(
                SsoConnectionEntity.builder().organizationId(ORGANIZATION).protocol("OIDC").displayName("Acme Okta")
                        .status("ENABLED").emailDomains("acme-legacy.com").keycloakIdpAlias("acme-okta").build())
                .getId();
    }

    @Test
    void findsByTheAddressAMemberHeld() {

        seedLink("sub-1", "d.okafor@acme-legacy.com");
        seedLink("sub-2", "j.bloggs@acme-legacy.com");

        var found = search("%okafor%", 20, 0);

        assertThat(found).extracting(SuccessionLinkEntity::getUserId).containsExactly("sub-1");
    }

    @Test
    void findsByTheAddressAMemberHoldsNow() {

        seedMember("sub-2", "Josephine Bloggs", "josephine.bloggs@acme-group.com");
        seedLink("sub-2", "j.bloggs@acme-legacy.com");
        // a second link, matching neither its own address nor sub-2's current one: proves the filter excludes it
        // rather than the implementation returning everything regardless of likeQuery
        seedLink("sub-9", "unrelated@nowhere.example");

        var found = search("%acme-group%", 20, 0);

        assertThat(found).extracting(SuccessionLinkEntity::getUserId).containsExactly("sub-2");
    }

    @Test
    void findsByTheNameAMemberHoldsNow() {

        // "kwame" appears only in the display name: not in the matched address, not in the current email. A search
        // that only reached matched_address/email would find nothing here.
        seedMember("sub-3", "Kwame Nkrumah", "kn2@acme.example");
        seedLink("sub-3", "k.nkrumah@acme-legacy.com");
        seedLink("sub-9", "unrelated@nowhere.example");

        var found = search("%kwame%", 20, 0);

        assertThat(found).extracting(SuccessionLinkEntity::getUserId).containsExactly("sub-3");
    }

    @Test
    void countsWhatTheSameQueryWouldReturn() {

        seedLink("sub-1", "d.okafor@acme-legacy.com");
        seedLink("sub-2", "j.bloggs@acme-legacy.com");

        assertThat(repository.countMatching(ORGANIZATION, connectionId, "%acme-legacy%")).isEqualTo(2);
        assertThat(repository.countMatching(ORGANIZATION, connectionId, "%okafor%")).isEqualTo(1);
    }

    @Test
    void ordersNewestFirstAndPagesByLimitAndOffset() {

        seedLink("sub-1", "one@acme-legacy.com", BASE);
        seedLink("sub-2", "two@acme-legacy.com", BASE.plusSeconds(60));
        seedLink("sub-3", "three@acme-legacy.com", BASE.plusSeconds(120));

        var firstPage = search("%%", 1, 0);
        var secondPage = search("%%", 1, 1);

        assertThat(firstPage).extracting(SuccessionLinkEntity::getUserId).containsExactly("sub-3");
        assertThat(secondPage).extracting(SuccessionLinkEntity::getUserId).containsExactly("sub-2");
    }

    @Test
    void ignoresALinkBelongingToAnotherOrganization() {

        seedLink("sub-1", "d.okafor@acme-legacy.com");
        // same connection id, a different organization_id on the row itself: only l.organization_id keeps this out
        repository.save(SuccessionLinkEntity.builder().organizationId(OTHER_ORGANIZATION).ssoConnectionId(connectionId)
                .userId("sub-intruder").matchedAddress("intruder@acme-legacy.com")
                .matchedBy(SuccessionMatchedBy.EXACT_ADDRESS.name()).linkedAt(BASE).build());

        var found = search("%%", 20, 0);

        assertThat(found).extracting(SuccessionLinkEntity::getUserId).containsExactly("sub-1");
    }

    @Test
    void theMemberJoinStaysScopedToTheLinksOwnOrganization() {

        // a member of another organization, sharing sub-cross's subject, whose name would match the query if the
        // join ever crossed organizations
        users.save(UserEntity.builder().organizationId(OTHER_ORGANIZATION).userId("sub-cross")
                .displayName("Globex Person").email("person@globex.example").active(true).scimId("sub-cross")
                .arrival(UserArrival.FIRST_SIGN_IN).build());
        seedLink("sub-cross", "unrelated@nowhere.example");

        var found = search("%globex%", 20, 0);

        assertThat(found).isEmpty();
    }

    private void seedLink(String userId, String matchedAddress) {

        seedLink(userId, matchedAddress, BASE);
    }

    private void seedLink(String userId, String matchedAddress, Instant linkedAt) {

        repository.save(SuccessionLinkEntity.builder().organizationId(ORGANIZATION).ssoConnectionId(connectionId)
                .userId(userId).matchedAddress(matchedAddress).matchedBy(SuccessionMatchedBy.EXACT_ADDRESS.name())
                .linkedAt(linkedAt).build());
    }

    private void seedMember(String userId, String displayName, String email) {

        users.save(UserEntity.builder().organizationId(ORGANIZATION).userId(userId).displayName(displayName)
                .email(email).active(true).scimId(userId).arrival(UserArrival.FIRST_SIGN_IN).build());
    }

    private List<SuccessionLinkEntity> search(String likeQuery, int limit, int offset) {

        return repository.search(SuccessionLinkSearch.builder().organizationId(ORGANIZATION).connectionId(connectionId)
                .likeQuery(likeQuery).limit(limit).offset(offset).build());
    }
}
