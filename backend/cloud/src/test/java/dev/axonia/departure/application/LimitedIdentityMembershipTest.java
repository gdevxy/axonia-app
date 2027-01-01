package dev.axonia.departure.application;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class LimitedIdentityMembershipTest {

    @Mock
    private LockedIdentityMembership steps;

    @Mock
    private IdentityRemoval removals;

    private final IdentityPlaces places = new IdentityPlaces(1, Duration.ofMillis(50));

    private LimitedIdentityMembership sut;

    @BeforeEach
    void setUp() {
        sut = new LimitedIdentityMembership(steps, places, removals);
    }

    @Test
    void whoeverFindsNoPlaceInTimeIsRefusedAndTheNextOneIsNot() {

        // given
        when(steps.confirm("northwind", "alice")).thenAnswer(_ -> {
            assertThatThrownBy(() -> sut.confirm("northwind", "bob")).isInstanceOf(IdentityProviderBusyException.class)
                    .hasMessageStartingWith("This membership is saved");
            assertThatThrownBy(() -> sut.addAheadOfReturn("northwind", "bob"))
                    .isInstanceOf(IdentityProviderBusyException.class).hasMessageStartingWith("Nothing has changed");
            return true;
        });

        // when / then
        assertThat(sut.confirm("northwind", "alice")).isTrue();
        verify(steps, never()).confirm(any(), eq("bob"));
        verify(steps, never()).addAheadOfReturn(any(), any());
        sut.addAheadOfReturn("northwind", "bob");
        verify(steps).addAheadOfReturn("northwind", "bob");
    }

    @Test
    void aStepThatFailsGivesItsPlaceBack() {

        // given
        when(steps.confirm("northwind", "alice")).thenThrow(new IllegalStateException("kc down")).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> sut.confirm("northwind", "alice")).isInstanceOf(IllegalStateException.class);
        assertThat(sut.confirm("northwind", "alice")).isTrue();
    }

    @Test
    void anInterruptedWaitIsRefusedAndStaysInterrupted() {

        // given
        Thread.currentThread().interrupt();

        // when / then
        assertThatThrownBy(() -> sut.confirm("northwind", "alice")).isInstanceOf(IdentityProviderBusyException.class);
        assertThat(Thread.interrupted()).isTrue();
    }

    @Test
    void passingOnStopsAtTheFirstFailureAndRefusesNobody() {

        // given
        doThrow(new IllegalStateException("kc down")).when(removals).catchUp("northwind", "bob");

        // when
        sut.passOn("northwind", List.of("alice", "bob", "carol"));

        // then
        verify(removals).catchUp("northwind", "alice");
        verify(removals, never()).catchUp("northwind", "carol");
    }

    @Test
    void passingOnWithoutAPlaceLeavesThemToTheSweep() {

        // given
        doAnswer(_ -> {
            sut.passOn("northwind", List.of("bob"));
            return null;
        }).when(removals).catchUp("northwind", "alice");

        // when
        sut.passOn("northwind", List.of("alice"));

        // then
        verify(removals, never()).catchUp("northwind", "bob");
    }

    @Test
    void onlyAFirstFewArePassedOnAtOnce() {

        // given
        var subjects = IntStream.range(0, 50).mapToObj(number -> "member-" + number).toList();

        // when
        sut.passOn("northwind", subjects);

        // then
        verify(removals, times(LimitedIdentityMembership.PASSED_ON_AT_ONCE)).catchUp(eq("northwind"), any());
    }
}
