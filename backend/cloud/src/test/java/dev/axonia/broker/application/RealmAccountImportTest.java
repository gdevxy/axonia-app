package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.adapter.in.event.PlatformAccountBackfillTest;
import dev.axonia.broker.adapter.out.keycloak.KeycloakRealmAccountsTest;
import dev.axonia.broker.adapter.out.persistence.PlatformAccountsAdapterTest;
import dev.axonia.broker.api.PlatformAccount;
import dev.axonia.broker.api.PlatformAccounts;
import dev.axonia.broker.application.port.out.EnterpriseWorkforce;
import dev.axonia.broker.application.port.out.RealmAccounts;
import dev.axonia.broker.domain.RealmAccount;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * What {@link RealmAccountImport} makes of the realm's users. Paging is {@link KeycloakRealmAccountsTest}'s, what a
 * repeat leaves alone is {@link PlatformAccountsAdapterTest}'s, and when it runs is
 * {@link PlatformAccountBackfillTest}'s.
 */
@MockitoSettings
public class RealmAccountImportTest {

    private static final Instant NOW = Instant.parse("2026-09-23T06:00:00Z");

    private static final Instant ADA_CREATED = Instant.parse("2025-03-14T10:15:00Z");

    @Mock
    private RealmAccounts realm;

    @Mock
    private EnterpriseWorkforce enterpriseOnlyMemberships;

    @Mock
    private PlatformAccounts accounts;

    @Test
    void recordsEveryPersonTheRealmHoldsFromTheirKeycloakCreationTime() {

        // given
        when(realm.all()).thenReturn(List
                .of(new RealmAccount("kc-ada", "ada", "ada@example.test", "Ada Lovelace", ADA_CREATED, true, false)));

        // when
        sut().importRealm();

        // then
        verify(accounts).recordIfAbsent(new PlatformAccount("kc-ada", "ada@example.test", "Ada Lovelace", ADA_CREATED));
    }

    @Test
    void skipsClientServiceAccounts() {

        // given
        when(realm.all()).thenReturn(List.of(new RealmAccount("kc-svc", "service-account-axonia-svc", null,
                "service-account-axonia-svc", NOW, true, false)));

        // when
        sut().importRealm();

        // then
        verify(accounts, never()).recordIfAbsent(any());
    }

    @Test
    void skipsDisabledUsers() {

        // given
        when(realm.all())
                .thenReturn(List.of(new RealmAccount("kc-off", "off", "off@example.test", "Off", NOW, false, false)));

        // when
        sut().importRealm();

        // then
        verify(accounts, never()).recordIfAbsent(any());
    }

    /**
     * An account created in the realm with a password still to set has no identity row until its first sign-in, so only
     * the pending password tells the backfill its holder never signed in.
     */
    @Test
    void skipsUsersWhoNeverSetTheirFirstPassword() {

        // given
        when(realm.all()).thenReturn(
                List.of(new RealmAccount("kc-admin", "admin@acme.test", "admin@acme.test", "Admin", NOW, true, true)));

        // when
        sut().importRealm();

        // then
        verify(accounts, never()).recordIfAbsent(any());
    }

    /** An enterprise's workforce is its data, so the backfill never turns it into accounts. */
    @Test
    void skipsPeopleWhoseOnlyPlaceOnAxoniaIsInsideAnEnterprise() {

        // given
        when(enterpriseOnlyMemberships.subjectsWithAnyEnterpriseIdentity()).thenReturn(Set.of("kc-employee"));
        when(realm.all()).thenReturn(List.of(
                new RealmAccount("kc-employee", "employee", "e@acme.test", "Employee", ADA_CREATED, true, false),
                new RealmAccount("kc-ada", "ada", "ada@example.test", "Ada Lovelace", ADA_CREATED, true, false)));

        // when
        sut().importRealm();

        // then
        verify(accounts).recordIfAbsent(new PlatformAccount("kc-ada", "ada@example.test", "Ada Lovelace", ADA_CREATED));
        verify(accounts, never())
                .recordIfAbsent(new PlatformAccount("kc-employee", "e@acme.test", "Employee", ADA_CREATED));
    }

    @Test
    void aPersonWithNoStatedCreationTimeOrUsernameIsFirstSeenNow() {

        // given
        when(realm.all()).thenReturn(List.of(new RealmAccount("kc-bob", null, null, "bob", null, true, false)));

        // when
        sut().importRealm();

        // then
        verify(accounts).recordIfAbsent(new PlatformAccount("kc-bob", null, "bob", NOW));
    }

    private RealmAccountImport sut() {

        return new RealmAccountImport(realm, enterpriseOnlyMemberships, accounts, Clock.fixed(NOW, ZoneOffset.UTC));
    }
}
