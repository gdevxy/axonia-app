package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.application.RouteTestUpdate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class JdbcSsoConnectionDomainStoreTest {

    private static final SsoConnectionDomainEntity STORED = SsoConnectionDomainEntity.builder().id(1L)
            .ssoConnectionId(2L).organizationId("organizationId-value").domain("domain-value")
            .keycloakIdpAlias("keycloakIdpAlias-value").lastTestOutcome("lastTestOutcome-value")
            .lastTestDetail("lastTestDetail-value").lastTestAt(Instant.parse("2026-08-17T10:00:00Z"))
            .succeededDomain("succeededDomain-value").createdAt(Instant.parse("2026-01-19T10:00:00Z"))
            .updatedAt(Instant.parse("2026-02-10T10:00:00Z")).version(12L).build();

    @Mock
    private SsoConnectionDomainRepository repository;

    @InjectMocks
    private JdbcSsoConnectionDomainStore sut;

    @Test
    void readsMapEveryRowTheRepositoryAnswers() {

        when(repository.findBySsoConnectionId(2L)).thenReturn(List.of(STORED));
        when(repository.findByOrganizationId("acme")).thenReturn(List.of(STORED));
        when(repository.findByOrganizationIdAndKeycloakIdpAlias("acme", "acme-sso")).thenReturn(Optional.of(STORED));

        assertThat(sut.findBySsoConnectionId(2L)).singleElement().usingRecursiveComparison().isEqualTo(STORED);
        assertThat(sut.findByOrganizationId("acme")).singleElement().usingRecursiveComparison().isEqualTo(STORED);
        assertThat(sut.findByOrganizationIdAndKeycloakIdpAlias("acme", "acme-sso")).get().usingRecursiveComparison()
                .isEqualTo(STORED);
    }

    @Test
    void writesReachTheRepositoryWithEveryField() {

        var update = RouteTestUpdate.builder().organizationId("acme").keycloakIdpAlias("acme-sso").build();
        var at = Instant.parse("2026-10-10T10:00:00Z");
        var rows = List.of(JdbcSsoConnectionDomainStore.toRecord(STORED));

        sut.deleteBySsoConnectionId(2L);
        sut.stampRouteTestResult(update, at);
        sut.saveAll(rows);
        sut.deleteAll(rows);

        verify(repository).deleteBySsoConnectionId(2L);
        verify(repository).stampRouteTestResult(update, at);
        verify(repository).saveAll(argThat(saved -> matchesStored(saved)));
        verify(repository).deleteAll(argThat(deleted -> matchesStored(deleted)));
    }

    private static boolean matchesStored(Iterable<? extends SsoConnectionDomainEntity> entities) {

        assertThat(entities).singleElement().usingRecursiveComparison().isEqualTo(STORED);
        return true;
    }
}
