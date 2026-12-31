package dev.axonia.identity.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ArrivingProfileTest {

    private static final UserAccount PUSHED = profile(1L).active(true).externalId("ext-1").build();
    private static final UserAccount PUSHED_TWICE = profile(2L).active(true).externalId("ext-2").build();
    private static final UserAccount PRESENT = profile(3L).active(true).userId("somebody").build();
    private static final UserAccount OFF = profile(4L).active(false).externalId("ext-4").build();
    private static final UserAccount OFF_AFTER_SIGNING_IN = profile(5L).active(false).externalId("ext-5")
            .userId("somebody").build();
    private static final UserAccount LEFT = profile(6L).active(false).userId("somebody").build();

    @Test
    void anAddressNobodyHoldsSaysNothing() {

        assertThat(ArrivingProfile.among(List.of())).isEqualTo(ArrivingProfile.NONE);
        assertThat(ArrivingProfile.NONE.isKnown()).isFalse();
    }

    @Test
    void theOneProfileWithoutASubjectIsTheirs() {

        // when
        var actual = ArrivingProfile.among(List.of(PUSHED));

        // then
        assertThat(actual.unclaimed()).contains(PUSHED);
        assertThat(actual.switchedOff()).isFalse();
        assertThat(actual.isKnown()).isTrue();
    }

    @Test
    void twoProfilesAtAnAddressAreNobodys() {

        assertThat(ArrivingProfile.among(List.of(PUSHED, PUSHED_TWICE))).isEqualTo(ArrivingProfile.NONE);
        assertThat(ArrivingProfile.among(List.of(PUSHED, PRESENT))).isEqualTo(ArrivingProfile.NONE);
    }

    @Test
    void aProfileThatHoldsASubjectStaysWithIt() {

        assertThat(ArrivingProfile.among(List.of(PRESENT))).isEqualTo(ArrivingProfile.NONE);
    }

    @Test
    void theOneSwitchedOffBeforeAnySignInIsTheirsAndKeepsThemOut() {

        // when
        var actual = ArrivingProfile.among(List.of(OFF));

        // then
        assertThat(actual.switchedOff()).isTrue();
        assertThat(actual.unclaimed()).contains(OFF);
    }

    @Test
    void severalSwitchedOffKeepThemOutAndAreNobodys() {

        // when
        var actual = ArrivingProfile.among(List.of(OFF, OFF_AFTER_SIGNING_IN));

        // then
        assertThat(actual.switchedOff()).isTrue();
        assertThat(actual.unclaimed()).isEmpty();
        assertThat(actual.isKnown()).isTrue();
        assertThat(ArrivingProfile.among(List.of(OFF_AFTER_SIGNING_IN))).isEqualTo(actual);
    }

    @Test
    void somebodyPresentDecidesOverAnybodySwitchedOff() {

        assertThat(ArrivingProfile.among(List.of(OFF, PRESENT))).isEqualTo(ArrivingProfile.NONE);
        assertThat(ArrivingProfile.among(List.of(OFF, PUSHED)).unclaimed()).contains(PUSHED);
    }

    @Test
    void somebodyWhoLeftBarsNobody() {

        assertThat(ArrivingProfile.among(List.of(LEFT))).isEqualTo(ArrivingProfile.NONE);
        assertThat(ArrivingProfile.among(List.of(LEFT, PUSHED)).unclaimed()).contains(PUSHED);
    }

    private static UserAccount.UserAccountBuilder profile(long id) {

        return UserAccount.builder().id(id).email("alice@example.test");
    }
}
