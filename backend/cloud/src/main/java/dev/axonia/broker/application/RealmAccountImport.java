package dev.axonia.broker.application;

import java.time.Clock;

import org.springframework.stereotype.Component;

import dev.axonia.broker.api.PlatformAccount;
import dev.axonia.broker.api.PlatformAccounts;
import dev.axonia.broker.application.port.out.EnterpriseWorkforce;
import dev.axonia.broker.application.port.out.RealmAccounts;
import dev.axonia.broker.domain.RealmAccount;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Records every person Keycloak already holds as a platform account, their Keycloak creation time standing in for when
 * axonia first saw them. {@code PlatformAccountBackfill} decides when this runs; this decides who counts.
 *
 * <p>
 * Three kinds of Keycloak user are not a person on axonia outside a tenant, and are skipped:
 * <ul>
 * <li>a client's service account, a user to Keycloak and nobody to axonia. Keycloak 26.7's listing already omits them
 * ({@code KeycloakRealmAccountsIntegrationTest} measures it); the skip keeps that a property of this class rather than
 * of one server version;</li>
 * <li>a disabled user, who cannot sign in, and one still to set their first password, who never has;</li>
 * <li>a person with an enterprise identity, active or deprovisioned, and no active hub membership. They are, or were,
 * the enterprise's workforce, and their data leaves with the enterprise. A deprovisioned one is counted too because a
 * SCIM delete leaves their Keycloak user enabled and in the Organization, so the realm cannot tell them from a person
 * who signed up alone. The sign-in writer records them later if they turn out to own their account, or once Keycloak no
 * longer lists them in the enterprise or lists them in a hub. {@link EnterpriseWorkforce} names them in one read for
 * the whole walk.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RealmAccountImport {

    private final RealmAccounts realm;
    private final EnterpriseWorkforce enterpriseOnlyMemberships;
    private final PlatformAccounts accounts;
    private final Clock clock;

    public void importRealm() {

        var workforce = enterpriseOnlyMemberships.subjectsWithAnyEnterpriseIdentity();
        var people = realm.all().stream().filter(RealmAccount::canSignIn)
                .filter(account -> !workforce.contains(account.subject())).toList();
        var recorded = people.stream().map(this::toPlatformAccount).filter(accounts::recordIfAbsent).count();
        log.info("Platform account backfill found {} people outside enterprises in Keycloak and recorded {} not yet "
                + "known", people.size(), recorded);
    }

    private PlatformAccount toPlatformAccount(RealmAccount account) {

        var firstSeenAt = account.createdAt() == null ? clock.instant() : account.createdAt();
        return new PlatformAccount(account.subject(), account.email(), account.displayName(), firstSeenAt);
    }
}
