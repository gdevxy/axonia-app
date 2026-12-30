package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import dev.axonia.organization.api.OrganizationIds;
import dev.axonia.shared.api.schedule.SweepHeartbeat;
import dev.axonia.shared.api.tenancy.OrganizationBoundAuthentication;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * No test context starts the clustered scheduler (ADR-0009), so nothing wired through Spring ever calls
 * {@link SsoWatchSweep#tick}. This class is the only thing that does, mirroring {@code CommunicationSweepTest}: mocked
 * collaborators, the real bean built by hand around them, and the scope proven by reading the real
 * {@code SecurityContext} from inside the mocked {@link SsoWatchUnit#check} call rather than by verifying a call order
 * on a fabricated collaborator.
 */
@ExtendWith(MockitoExtension.class)
class SsoWatchSweepTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-09-06T04:00:00Z"), ZoneOffset.UTC);

    @Mock
    private OrganizationIds organizationIds;

    @Mock
    private SsoWatchUnit unit;

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    private SsoWatchSweep sweep;

    @BeforeEach
    void buildTheSweep() {

        sweep = new SsoWatchSweep(organizationIds, unit,
                new SweepHeartbeat(meters, CLOCK, List.of(new BrokerMeters())));
    }

    @AfterEach
    void clearSecurityContext() {

        SecurityContextHolder.clearContext();
    }

    /**
     * The name the tick reports itself under, not merely that it reports. Nothing else in the suite would notice
     * {@code SsoWatchSweep} heartbeating under some other sweep's name: that sweep's deadman would then be refreshed by
     * this tick instead, so the watch itself could die and never alert.
     */
    @Test
    void theTickIsHeartbeatedUnderItsOwnSweepName() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1"));

        sweep.tick();

        assertThat(successesOf("sso-watch")).isEqualTo(1.0);
    }

    @Test
    void everyActiveEnterpriseOrganizationIsWatchedOnTheTick() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1", "org-2"));

        sweep.tick();

        verify(unit).check("org-1");
        verify(unit).check("org-2");
    }

    @Test
    void oneOrganizationFailingDoesNotAbortTheTickForTheRest() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1", "org-2"));
        doThrow(new IllegalStateException("boom")).when(unit).check("org-1");

        sweep.tick();

        verify(unit).check("org-2");
    }

    /**
     * The authentication is captured into an {@link AtomicReference} inside the mocked call and asserted only after
     * {@link SsoWatchSweep#tick} returns, deliberately outside the {@code doAnswer}. Asserting inside it, as an earlier
     * version of this test did via a {@code currentScope()} helper that cast
     * {@code SecurityContextHolder.getContext().getAuthentication()} straight to
     * {@code OrganizationBoundAuthentication} and called {@code .organizationId()} on the result, is the hole
     * {@code CommunicationSweepTest} has: if {@code OrganizationScope.runAs} were deleted so
     * {@code unit.check(organizationId)} ran directly, that cast would see a null authentication - casting {@code null}
     * throws nothing, but the following {@code .organizationId()} call throws a {@code NullPointerException}, a
     * {@code RuntimeException} the tick's own per-organization {@code try/catch} swallows as just another failing unit,
     * so {@code verify(unit).check("org-1")} would still pass - the exact mutation this test exists to catch would
     * leave it green. Capturing and asserting afterward means a null capture instead fails the test with an
     * {@code AssertionError} raised outside {@code tick()} entirely, where neither catch can reach it.
     */
    @Test
    void theScopeWrapsTheTransactionalUnitRatherThanSittingInsideIt() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1"));
        var captured = new AtomicReference<Authentication>();
        doAnswer(invocation -> {
            captured.set(SecurityContextHolder.getContext().getAuthentication());
            return null;
        }).when(unit).check("org-1");

        sweep.tick();

        assertThat(captured.get()).isInstanceOfSatisfying(OrganizationBoundAuthentication.class,
                auth -> assertThat(auth.organizationId()).isEqualTo("org-1"));
    }

    private double successesOf(String sweep) {

        return meters.get("axonia.sweep.runs").tag("sweep", sweep).tag("outcome", "success").counter().count();
    }
}
