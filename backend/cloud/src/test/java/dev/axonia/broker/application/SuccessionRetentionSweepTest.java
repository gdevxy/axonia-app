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
 * {@link SuccessionRetentionSweep#tick}. This class is the only thing that does, mirroring {@code SsoWatchSweepTest}:
 * mocked collaborators, the real bean built by hand around them, and the scope proven by reading the real
 * {@code SecurityContext} from inside the mocked {@link SuccessionRetentionUnit#sweep} call rather than by verifying a
 * call order on a fabricated collaborator.
 */
@ExtendWith(MockitoExtension.class)
class SuccessionRetentionSweepTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-09-11T04:00:00Z"), ZoneOffset.UTC);

    @Mock
    private OrganizationIds organizationIds;

    @Mock
    private SuccessionRetentionUnit unit;

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    private SuccessionRetentionSweep sweep;

    @BeforeEach
    void buildTheSweep() {

        sweep = new SuccessionRetentionSweep(organizationIds, unit,
                new SweepHeartbeat(meters, CLOCK, List.of(new BrokerMeters())));
    }

    @AfterEach
    void clearSecurityContext() {

        SecurityContextHolder.clearContext();
    }

    /**
     * The name the tick reports itself under, not merely that it reports. Nothing else in the suite would notice this
     * tick heartbeating under some other sweep's name: that sweep's deadman would then be refreshed by this one
     * instead, so the purge could die and never alert while personal data accumulated past its retention.
     */
    @Test
    void theTickIsHeartbeatedUnderItsOwnSweepName() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1"));

        sweep.tick();

        assertThat(successesOf("succession-retention")).isEqualTo(1.0);
    }

    @Test
    void everyActiveEnterpriseOrganizationIsSweptOnTheTick() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1", "org-2"));

        sweep.tick();

        verify(unit).sweep("org-1");
        verify(unit).sweep("org-2");
    }

    @Test
    void oneOrganizationFailingDoesNotAbortTheTickForTheRest() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1", "org-2"));
        doThrow(new IllegalStateException("boom")).when(unit).sweep("org-1");

        sweep.tick();

        verify(unit).sweep("org-2");
    }

    /**
     * The authentication is captured into an {@link AtomicReference} inside the mocked call and asserted only after
     * {@link SuccessionRetentionSweep#tick} returns, deliberately outside the {@code doAnswer}, for the reason
     * {@code SsoWatchSweepTest}'s own drive of this states at length: asserting inside it would let the very mutation
     * being guarded against - deleting {@code OrganizationScope.runAs} so the unit ran unscoped - throw a
     * {@code NullPointerException} that the tick's per-organization {@code try/catch} swallows as just another failing
     * unit, leaving the test green. Here the scope is load-bearing in a way the watch's is not: the delete this wraps
     * runs against a table under row-level security.
     */
    @Test
    void theScopeWrapsTheTransactionalUnitRatherThanSittingInsideIt() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1"));
        var captured = new AtomicReference<Authentication>();
        doAnswer(invocation -> {
            captured.set(SecurityContextHolder.getContext().getAuthentication());
            return 0;
        }).when(unit).sweep("org-1");

        sweep.tick();

        assertThat(captured.get()).isInstanceOfSatisfying(OrganizationBoundAuthentication.class,
                auth -> assertThat(auth.organizationId()).isEqualTo("org-1"));
    }

    private double successesOf(String sweep) {

        return meters.get("axonia.sweep.runs").tag("sweep", sweep).tag("outcome", "success").counter().count();
    }
}
