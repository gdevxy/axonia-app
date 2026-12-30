package dev.axonia.ring.application;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import dev.axonia.IsolationProbe;
import dev.axonia.PersonRowsRoleConnectedTestSupport;
import dev.axonia.privacy.application.PersonPurge;
import dev.axonia.ring.domain.Ring;
import dev.axonia.shared.api.personaldata.PersonErasure;
import dev.axonia.shared.api.tenancy.SubjectScope;

import static java.time.Instant.EPOCH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Rings as {@code axonia_app}, the role the row security of {@code person_ring} binds. */
class RingsRlsTest extends PersonRowsRoleConnectedTestSupport {

    private static final String ALICE = "ring-alice";

    private static final String BOB = "ring-bob";

    @Autowired
    private Rings rings;

    @Autowired
    private PersonPurge personPurge;

    @AfterEach
    void signOut() {

        SecurityContextHolder.clearContext();
    }

    @Test
    void aRingChosenIsWorn() {

        // given
        signInWithNoOrganization(ALICE);

        // when
        rings.choose(ALICE, Ring.TEAL);

        // then
        assertThat(rings.wornBy(ALICE)).contains(Ring.TEAL);
    }

    @Test
    void aRingIsReplaced() {

        // given
        signInWithNoOrganization(ALICE);
        rings.choose(ALICE, Ring.TEAL);

        // when
        rings.choose(ALICE, Ring.EMBER);

        // then
        assertThat(rings.wornBy(ALICE)).contains(Ring.EMBER);
    }

    @Test
    void aRingIsTakenOff() {

        // given
        signInWithNoOrganization(ALICE);
        rings.choose(ALICE, Ring.TEAL);

        // when
        rings.takeOff(ALICE);

        // then
        assertThat(rings.wornBy(ALICE)).isEmpty();
    }

    @Test
    void takingOffARingNobodyWearsIsQuiet() {

        // given
        signInWithNoOrganization(ALICE);

        // when
        rings.takeOff(ALICE);

        // then
        assertThat(rings.wornBy(ALICE)).isEmpty();
    }

    @Test
    @IsolationProbe("person_ring")
    void nobodyWritesSomebodyElsesRing() {

        // given
        signInWithNoOrganization(ALICE);
        rings.choose(ALICE, Ring.GOLD);
        signInWithNoOrganization(BOB);

        // when
        rings.takeOff(ALICE);

        // then
        assertThat(rings.wornBy(ALICE)).contains(Ring.GOLD);
        assertThatThrownBy(() -> rings.choose(ALICE, Ring.FERN)).hasStackTraceContaining("row-level security");
        assertThatThrownBy(() -> rings.choose("ring-carol", Ring.FERN)).hasStackTraceContaining("row-level security");
    }

    @Test
    void ringsShowInsideACompany() {

        // given
        signInWithNoOrganization(ALICE);
        rings.choose(ALICE, Ring.VIOLET);

        // when
        signInTo("ring-company", BOB);
        var actual = rings.among(List.of(ALICE, BOB));

        // then
        assertThat(actual).isEqualTo(Map.of(ALICE, Ring.VIOLET));
    }

    @Test
    void askingAboutNobodyAnswersNothing() {

        assertThat(rings.among(List.of())).isEmpty();
    }

    @Test
    void erasingThePersonTakesTheirRingAndNobodyElses() {

        // given
        signInWithNoOrganization(ALICE);
        rings.choose(ALICE, Ring.GOLD);
        signInWithNoOrganization(BOB);
        rings.choose(BOB, Ring.STEEL);
        SecurityContextHolder.clearContext();
        var erasure = PersonErasure.builder().subject(ALICE).surrogateId("erased:ring-alice").erasedAt(EPOCH).build();

        // when
        var counts = SubjectScope.runAs(ALICE, () -> personPurge.eraseFrom(erasure));

        // then
        assertThat(counts.deleted()).isOne();
        assertThat(rings.among(List.of(ALICE, BOB))).isEqualTo(Map.of(BOB, Ring.STEEL));
    }

    private static void signInWithNoOrganization(String subject) {

        signIn(Jwt.withTokenValue("t").header("alg", "none").subject(subject).build());
    }

    private static void signInTo(String organization, String subject) {

        signIn(Jwt.withTokenValue("t").header("alg", "none").subject(subject).claim("org", organization).build());
    }

    private static void signIn(Jwt jwt) {

        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
