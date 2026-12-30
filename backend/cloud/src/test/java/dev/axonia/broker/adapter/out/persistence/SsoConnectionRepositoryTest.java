package dev.axonia.broker.adapter.out.persistence;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;

import dev.axonia.JdbcTestSupport;
import dev.axonia.broker.domain.SecretExpiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SsoConnectionRepositoryTest extends JdbcTestSupport {

    @Autowired
    SsoConnectionRepository repository;

    @Test
    void persistsAndReadsBackByTenant() {

        // given
        repository
                .save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC").displayName("Acme Okta")
                        .status("DRAFT").emailDomains("acme.example,acme.test").keycloakIdpAlias("acme-okta").build());

        // when
        var found = repository.findByOrganizationId("default");

        // then
        assertThat(found).hasSize(1);
        assertThat(found.get(0).getKeycloakIdpAlias()).isEqualTo("acme-okta");
        assertThat(repository.findByOrganizationId("nobody")).isEmpty(); // organization-scoped query, not RLS
    }

    @Test
    void persistsAndReadsHealthColumns() {

        // given
        var saved = repository.save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC")
                .displayName("Acme Okta").status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-okta")
                .health("UNHEALTHY").healthDetail("mapper groups-importer has an unsupported type")
                .healthCheckedAt(Instant.parse("2026-07-17T10:00:00Z")).build());

        // when
        var reloaded = repository.findByOrganizationIdAndId("default", saved.getId()).orElseThrow();

        // then
        assertThat(reloaded.getHealth()).isEqualTo("UNHEALTHY");
        assertThat(reloaded.getHealthDetail()).isEqualTo("mapper groups-importer has an unsupported type");
        assertThat(reloaded.getHealthCheckedAt()).isEqualTo(Instant.parse("2026-07-17T10:00:00Z"));
    }

    @Test
    void persistsAndReadsProviderColumns() {

        // given
        var saved = repository.save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC")
                .displayName("Acme Entra").status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-entra")
                .provider("ENTRA").aadTenantId("11111111-2222-3333-4444-555555555555").build());

        // when
        var actual = repository.findByOrganizationIdAndId("default", saved.getId()).orElseThrow();

        // then
        assertThat(actual.getProvider()).isEqualTo("ENTRA");
        assertThat(actual.getAadTenantId()).isEqualTo("11111111-2222-3333-4444-555555555555");
    }

    @Test
    void persistsAndReadsMetadataColumns() {

        // given
        var saved = repository.save(SsoConnectionEntity.builder().organizationId("default").protocol("SAML")
                .displayName("Acme Entra").status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-entra")
                .samlMetadataUrl("https://idp.example/metadata").metadataReachable(Boolean.TRUE)
                .metadataCheckedAt(Instant.parse("2026-09-06T10:00:00Z"))
                .metadataConfirmedAt(Instant.parse("2026-09-06T10:00:00Z")).providerClientId("client-123").build());

        // when
        var reloaded = repository.findByOrganizationIdAndId("default", saved.getId()).orElseThrow();

        // then
        assertThat(reloaded.getSamlMetadataUrl()).isEqualTo("https://idp.example/metadata");
        assertThat(reloaded.getMetadataReachable()).isTrue();
        assertThat(reloaded.getMetadataCheckedAt()).isEqualTo(Instant.parse("2026-09-06T10:00:00Z"));
        assertThat(reloaded.getMetadataConfirmedAt()).isEqualTo(Instant.parse("2026-09-06T10:00:00Z"));
        assertThat(reloaded.getProviderClientId()).isEqualTo("client-123");
    }

    @Test
    void leavesMetadataReachableNullWhenNeverChecked() {

        // given
        var saved = repository
                .save(SsoConnectionEntity.builder().organizationId("default").protocol("SAML").displayName("Acme Entra")
                        .status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-entra").build());

        // when
        var reloaded = repository.findByOrganizationIdAndId("default", saved.getId()).orElseThrow();

        // then
        assertThat(reloaded.getMetadataReachable()).isNull();
    }

    @Test
    void refusesASecondConnectionClaimingTheSameAadTenant() {

        // given - the index is global and partial (WHERE aad_tenant_id IS NOT NULL), so it also bites across
        // Organizations; RLS does not scope a unique index, which is exactly why it can enforce the cross-tenant rule
        repository.save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC")
                .displayName("Acme Entra").status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-entra")
                .provider("ENTRA").aadTenantId("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee").build());

        var duplicate = SsoConnectionEntity.builder().organizationId("default").protocol("OIDC")
                .displayName("Globex Entra").status("ENABLED").emailDomains("globex.example")
                .keycloakIdpAlias("globex-entra").provider("ENTRA").aadTenantId("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")
                .build();

        // when/then
        assertThatThrownBy(() -> repository.save(duplicate)).hasMessageContaining("uq_sso_connection_aad_tenant_id");
    }

    /**
     * <strong>Why {@code SsoConnectionService.saveEnabledClaimingTenant} resolves everything it needs before the
     * save.</strong> That method compensates a tenant-conflict failure by removing the Keycloak identity provider the
     * request had just brokered, and the exception it compensates is exactly the violation above: a real Postgres
     * 23505, inside a {@code @Transactional} method. From that moment Postgres refuses every further statement on the
     * connection with {@code 25P02}, so a read issued from the catch block throws, the best-effort catch there swallows
     * it, and the identity provider is silently never removed - on every tenant-conflict path, not only a succession
     * one.
     *
     * <p>
     * This is a fact about Postgres rather than about our code, and that is the point of pinning it: a Mockito drive
     * answers a read on an aborted transaction perfectly happily, so no unit test can fail the way production would.
     * {@code SsoConnectionServiceTest.update_asksWhichAliasesAreDestroyableBeforeTheSaveThatMayAbortTheTransaction}
     * pins the ordering that this fact is the reason for.
     */
    @Test
    void aReadAfterAUniqueViolationIsRefusedOnTheAbortedTransaction() {

        // given - the same violation the tenant-conflict compensation is written against
        repository.save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC")
                .displayName("Acme Entra").status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-entra")
                .provider("ENTRA").aadTenantId("cccccccc-cccc-cccc-cccc-cccccccccccc").build());
        var duplicate = SsoConnectionEntity.builder().organizationId("default").protocol("OIDC")
                .displayName("Globex Entra").status("ENABLED").emailDomains("globex.example")
                .keycloakIdpAlias("globex-entra").provider("ENTRA").aadTenantId("cccccccc-cccc-cccc-cccc-cccccccccccc")
                .build();
        assertThatThrownBy(() -> repository.save(duplicate)).isInstanceOf(DataIntegrityViolationException.class);

        // when/then - anything at all, on this transaction, from here on. Asserted on Postgres's own words rather
        // than on the exception type alone: a bare DataAccessException would also be satisfied by an unrelated
        // failure, and then a green run would prove that something threw rather than that THIS is what refused.
        assertThatThrownBy(() -> repository.findByOrganizationIdAndSucceedsConnectionId("default", 1L))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("current transaction is aborted");
    }

    @Test
    void allowsManyConnectionsWithoutAnAadTenant() {

        // given - the index is partial, so the null tenant every non-Entra connection carries is not constrained
        repository.save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC").displayName("One")
                .status("ENABLED").emailDomains("a.example").keycloakIdpAlias("one").build());
        repository.save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC").displayName("Two")
                .status("ENABLED").emailDomains("b.example").keycloakIdpAlias("two").build());

        // when
        var actual = repository.findByOrganizationId("default");

        // then
        assertThat(actual).hasSize(2);
    }

    @Test
    void allowsTwoDraftConnectionsToNameTheSameAadTenant() {

        // given - a draft has not claimed its tenant yet, so the partial index must ignore DRAFT rows
        repository.save(SsoConnectionEntity.builder().organizationId("default").protocol("SAML")
                .displayName("Acme Entra").status("DRAFT").emailDomains("acme.example").keycloakIdpAlias("acme-entra")
                .provider("ENTRA").aadTenantId("dddddddd-dddd-dddd-dddd-dddddddddddd").build());

        var secondDraft = SsoConnectionEntity.builder().organizationId("globex").protocol("SAML")
                .displayName("Globex Entra").status("DRAFT").emailDomains("globex.example")
                .keycloakIdpAlias("globex-entra").provider("ENTRA").aadTenantId("dddddddd-dddd-dddd-dddd-dddddddddddd")
                .build();

        // when
        var saved = repository.save(secondDraft);

        // then - no unique-index violation; both drafts coexist naming the same tenant
        assertThat(saved.getId()).isNotNull();
    }

    @Test
    void findsByOrganizationAndKeycloakIdpAlias() {

        // given
        repository.save(SsoConnectionEntity.builder().organizationId("acme").protocol("OIDC").displayName("Acme SSO")
                .status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-sso").build());

        // when / then
        assertThat(repository.findByOrganizationIdAndKeycloakIdpAlias("acme", "acme-sso")).isPresent();
        assertThat(repository.findByOrganizationIdAndKeycloakIdpAlias("acme", "vanished")).isEmpty();
        assertThat(repository.findByOrganizationIdAndKeycloakIdpAlias("nobody", "acme-sso")).isEmpty();
    }

    @Test
    void persistsProviderDefaultingToTheGenericOidcEntry() {

        // given
        var saved = repository
                .save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC").displayName("Acme Okta")
                        .status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-okta").build());

        // when
        var actual = repository.findByOrganizationIdAndId("default", saved.getId()).orElseThrow();

        // then
        assertThat(actual.getProvider()).isEqualTo("GENERIC_OIDC");
        assertThat(actual.getAadTenantId()).isNull();
    }

    @Test
    void aConnectionWithNothingStatedIsUnknownRatherThanNull() {

        // given
        var saved = repository
                .save(SsoConnectionEntity.builder().organizationId("default").protocol("OIDC").displayName("Acme Okta")
                        .status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-okta").build());

        // when
        var reloaded = repository.findByOrganizationIdAndId("default", saved.getId()).orElseThrow();

        // then
        assertThat(reloaded.getOidcSecretExpiry()).isEqualTo(SecretExpiry.UNKNOWN.name());
        assertThat(reloaded.getOidcSecretExpiresAt()).isNull();
    }

    @Test
    void refusesADatedRowCarryingNoDate() {

        // given
        var broken = SsoConnectionEntity.builder().organizationId("default").protocol("OIDC").displayName("Acme Okta")
                .status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-okta")
                .oidcSecretExpiry(SecretExpiry.DATED.name()).oidcSecretExpiresAt(null).build();

        // when/then
        assertThatThrownBy(() -> repository.save(broken)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesADateOnARowThatDoesNotClaimOne() {

        // given
        var broken = SsoConnectionEntity.builder().organizationId("default").protocol("OIDC").displayName("Acme Okta")
                .status("ENABLED").emailDomains("acme.example").keycloakIdpAlias("acme-okta")
                .oidcSecretExpiry(SecretExpiry.NEVER_EXPIRES.name())
                .oidcSecretExpiresAt(Instant.parse("2027-03-12T00:00:00Z")).build();

        // when/then
        assertThatThrownBy(() -> repository.save(broken)).isInstanceOf(DataIntegrityViolationException.class);
    }
}
