package dev.axonia.departure.application;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class LimitedIdentityMembershipTest {

    @Mock
    private LockedIdentityMembership steps;

    private final IdentityPlaces places = new IdentityPlaces(1, Duration.ofMillis(50));

    private LimitedIdentityMembership sut;

    @BeforeEach
    void setUp() {
        sut = new LimitedIdentityMembership(steps, places);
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
}
