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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailDomainReleaseSweepTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-09-11T04:00:00Z"), ZoneOffset.UTC);

    @Mock
    private OrganizationIds organizationIds;

    @Mock
    private EmailDomainRelease unit;

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    private EmailDomainReleaseSweep sweep;

    @BeforeEach
    void buildTheSweep() {

        sweep = new EmailDomainReleaseSweep(organizationIds, unit,
                new SweepHeartbeat(meters, CLOCK, List.of(new BrokerMeters())));
    }

    @AfterEach
    void clearSecurityContext() {

        SecurityContextHolder.clearContext();
    }

    @Test
    void theTickIsHeartbeatedUnderItsOwnSweepName() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1"));

        sweep.tick();

        assertThat(successesOf("email-domain-release")).isEqualTo(1.0);
    }

    @Test
    void onlyAnOrganizationWithSomethingDueIsSettled() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1", "org-2"));
        when(unit.isDue("org-2")).thenReturn(true);

        sweep.tick();

        verify(unit, never()).settle("org-1");
        verify(unit).settle("org-2");
    }

    @Test
    void oneOrganizationFailingDoesNotAbortTheTickForTheRest() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1", "org-2"));
        when(unit.isDue(any())).thenReturn(true);
        doThrow(new IllegalStateException("boom")).when(unit).settle("org-1");

        sweep.tick();

        verify(unit).settle("org-2");
    }

    @Test
    void theScopeWrapsTheTransactionalUnitRatherThanSittingInsideIt() {

        when(organizationIds.ofKind("ENTERPRISE")).thenReturn(List.of("org-1"));
        when(unit.isDue("org-1")).thenReturn(true);
        var captured = new AtomicReference<Authentication>();
        doAnswer(invocation -> {
            captured.set(SecurityContextHolder.getContext().getAuthentication());
            return 0;
        }).when(unit).settle("org-1");

        sweep.tick();

        assertThat(captured.get()).isInstanceOfSatisfying(OrganizationBoundAuthentication.class,
                auth -> assertThat(auth.organizationId()).isEqualTo("org-1"));
    }

    private double successesOf(String sweep) {

        return meters.get("axonia.sweep.runs").tag("sweep", sweep).tag("outcome", "success").counter().count();
    }
}
