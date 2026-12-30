package dev.axonia.broker.adapter.out.identity;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.application.EntraTenantProof;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionRecordMother;
import dev.axonia.identity.api.IdpProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class SsoConnectionIdpResolverTest {

    @Mock
    private SsoConnectionStore repository;

    @Mock
    private EntraTenantProof tenantProof;

    @InjectMocks
    private SsoConnectionIdpResolver sut;

    @Test
    void resolve_entraConnection_returnsProviderAndTenant() {

        // given
        when(repository.findByOrganizationId("acme"))
                .thenReturn(List.of(SsoConnectionRecordMother.entra().id(1L).build()));

        // when
        var actual = sut.resolve("acme");

        // then
        assertThat(actual).isPresent();
        assertThat(actual.get().provider()).isEqualTo(IdpProvider.ENTRA);
        assertThat(actual.get().aadTenantId()).isEqualTo("11111111-2222-3333-4444-555555555555");
    }

    /**
     * Every Graph call site reads this flag rather than looking the connection up again, so a resolver that failed to
     * carry the verdict would leave the whole gate open while nothing else changed.
     */
    @Test
    void resolve_carriesWhetherTheTenantHasBeenProved() {

        // given
        var proved = SsoConnectionRecordMother.entra().id(1L).build();
        when(repository.findByOrganizationId("acme")).thenReturn(List.of(proved));
        when(tenantProof.graphReadsAllowed(proved)).thenReturn(true);

        // when / then
        assertThat(sut.resolve("acme").orElseThrow().graphReadsAllowed()).isTrue();
    }

    @Test
    void resolve_unprovedTenant_refusesGraphReads() {

        // given - graphReadsAllowed is false by default on the unstubbed mock
        when(repository.findByOrganizationId("acme"))
                .thenReturn(List.of(SsoConnectionRecordMother.entra().id(1L).build()));

        // when / then
        assertThat(sut.resolve("acme").orElseThrow().graphReadsAllowed()).isFalse();
    }

    @Test
    void resolve_noConnection_returnsEmpty() {

        // given
        when(repository.findByOrganizationId("a-hub")).thenReturn(List.of());

        // when
        var actual = sut.resolve("a-hub");

        // then
        assertThat(actual).isEmpty();
    }

    @Test
    void resolve_severalConnections_prefersTheLowestId() {

        // given
        when(repository.findByOrganizationId("acme")).thenReturn(List.of(SsoConnectionRecordMother.any().id(7L).build(),
                SsoConnectionRecordMother.entra().id(2L).build()));

        // when
        var actual = sut.resolve("acme");

        // then
        assertThat(actual.orElseThrow().provider()).isEqualTo(IdpProvider.ENTRA);
    }

}
