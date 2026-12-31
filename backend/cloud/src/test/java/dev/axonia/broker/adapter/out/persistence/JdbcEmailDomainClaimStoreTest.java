package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class JdbcEmailDomainClaimStoreTest {

    private static final EmailDomainClaimEntity STORED = EmailDomainClaimEntity.builder().id(1L)
            .organizationId("organizationId-value").domain("domain-value").token("token-value")
            .verifiedAt(Instant.parse("2026-05-14T10:00:00Z")).proofMethod("proofMethod-value")
            .vouchedByConnectionId(7L).createdAt(Instant.parse("2026-08-17T10:00:00Z"))
            .updatedAt(Instant.parse("2026-09-18T10:00:00Z")).version(10L).build();

    @Mock
    private EmailDomainClaimRepository repository;

    @InjectMocks
    private JdbcEmailDomainClaimStore sut;

    @Test
    void readsMapEveryRowTheRepositoryAnswers() {

        when(repository.findByOrganizationIdOrderByDomain("acme")).thenReturn(List.of(STORED));
        when(repository.findByOrganizationIdAndDomain("acme", "acme.example")).thenReturn(Optional.of(STORED));
        when(repository.findByOrganizationIdAndVerifiedAtNotNullOrderByDomain("acme")).thenReturn(List.of(STORED));
        when(repository.findByOrganizationIdAndVouchedByConnectionId("acme", 2L)).thenReturn(List.of(STORED));
        when(repository.countByOrganizationId("acme")).thenReturn(5L);

        assertThat(sut.findByOrganizationIdOrderByDomain("acme")).singleElement().usingRecursiveComparison()
                .isEqualTo(STORED);
        assertThat(sut.findByOrganizationIdAndDomain("acme", "acme.example")).get().usingRecursiveComparison()
                .isEqualTo(STORED);
        assertThat(sut.findProved("acme")).singleElement().usingRecursiveComparison().isEqualTo(STORED);
        assertThat(sut.findByOrganizationIdAndVouchedByConnectionId("acme", 2L)).singleElement()
                .usingRecursiveComparison().isEqualTo(STORED);
        assertThat(sut.countByOrganizationId("acme")).isEqualTo(5L);
    }

    @Test
    void writesReachTheRepositoryWithEveryField() {

        var captor = ArgumentCaptor.forClass(EmailDomainClaimEntity.class);
        when(repository.save(captor.capture())).thenReturn(STORED);

        var saved = sut.save(JdbcEmailDomainClaimStore.toRecord(STORED));
        sut.saveAll(List.of(JdbcEmailDomainClaimStore.toRecord(STORED)));
        sut.deleteByOrganizationIdAndDomain("acme", "acme.example");

        assertThat(captor.getValue()).usingRecursiveComparison().isEqualTo(STORED);
        assertThat(saved).usingRecursiveComparison().isEqualTo(STORED);
        verify(repository).saveAll(argThat(entities -> {
            assertThat(entities).singleElement().usingRecursiveComparison().isEqualTo(STORED);
            return true;
        }));
        verify(repository).deleteByOrganizationIdAndDomain("acme", "acme.example");
    }
}
