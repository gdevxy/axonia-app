package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.port.out.SamlMetadataDocuments;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SecretExpiry;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.communication.api.CommunicationPort;
import dev.axonia.communication.api.OutboundMessage;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.identity.api.spi.PermissionHolders;
import dev.axonia.shared.api.web.PublicUrls;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * One organization's SSO watch, asking two questions of every connection it owns: whether its SAML metadata descriptor
 * still answers, and whether its OIDC credential is close enough to expiring to warn somebody about.
 *
 * <p>
 * Carries no {@code @Transactional} spanning the loop, exactly as {@code SweepUnit}'s {@code produce}/{@code drain} in
 * {@code communication} carry none, and for the identical reason: a transaction held open across
 * {@link SamlMetadataDocuments#fetch}'s outbound network call would pin one primary-pool connection for the whole of
 * every fetch in the loop. With the shared outbound client's 2s connect / 10s read timeouts, three dead descriptor URLs
 * in one organization would hold a pooled connection for roughly half a minute doing nothing but waiting on a
 * customer's server. {@link #check} itself opens no transaction of its own either, and neither does Spring Data JDBC on
 * its behalf: for a query method declared only on {@link SsoConnectionStore}, the repository infrastructure finds no
 * transaction attribute on the method, the interface, or a target-class counterpart, and starts nothing (verified
 * against {@code spring-data-commons-4.1.1}'s {@code RepositoryAnnotationTransactionAttributeSource
 * .computeTransactionAttribute}). Each statement below instead commits on its own, because HikariCP's
 * {@code autoCommit} defaults to {@code true} and nothing in {@code application.properties} overrides it - the same
 * default {@link ConnectionTestVerdict#record} relies on, which likewise carries no {@code @Transactional} of its own.
 * That default is load-bearing rather than incidental: a pool reconfigured to {@code autoCommit=false} would silently
 * discard every stamp the moment its connection returned to the pool, and no test in this suite would catch the
 * regression, because {@code SsoWatchUnitTest} extends {@code JdbcTestSupport}, whose {@code @DataJdbcTest} supplies
 * its own surrounding transaction and would mask exactly this loss. The expiry question below reaches no network at
 * all, but it shares the same loop and the same no-transaction rule as the metadata question, rather than drawing its
 * own boundary, so the two can never disagree about what one pass over an organization's connections means.
 *
 * <p>
 * Row-Level Security scoping needs none of the above to hold. {@code OrganizationAwareDataSource} sets
 * {@code app.current_org} with a session-scoped {@code set_config(..., false)} at connection <strong>acquire</strong>,
 * not at transaction start, so every connection checked out for the read below or for a stamp - whether or not a
 * transaction wraps it - carries the GUC {@link SsoWatchSweep}'s {@code OrganizationScope.runAs} put in place, for as
 * long as {@link #check} keeps running on this thread. That is also why {@code runAs} still has to WRAP this entry
 * point rather than sit inside it (ADR-0027): the GUC is set once per acquired connection, and a scope entered after a
 * connection was already checked out would simply be too late for that connection.
 *
 * <p>
 * {@link SsoConnectionStore#stampMetadataCheck} is a targeted {@code @Modifying} UPDATE of the three freshness columns
 * alone, for the same reason {@link SsoConnectionStore#stampTenantProvedAt} and
 * {@link SsoConnectionStore#stampTestResult} already are: an entity {@code save} compares {@code @Version}, so one
 * connection an administrator happens to be mid-editing would throw {@code OptimisticLockingFailureException} - and
 * because each stamp is now its own statement rather than one save shared by every connection in an organization's
 * transaction, that failure costs only its own connection's stamp, never every other connection's for the day. It also
 * leaves {@code version} and {@code updated_at} untouched: a background watch confirming a URL still answers is not an
 * edit an administrator made. It further conditions on the connection still naming the same URL this outcome was
 * fetched for, guarding the window {@link SamlMetadataDocuments#fetch} is open for against an administrator repointing
 * the connection mid-fetch - see its own javadoc for what that guards against and which way it errs.
 *
 * <p>
 * Public so that {@code OrganizationScope.runAs} can call this through a real bean reference.
 *
 * <p>
 * This never writes a certificate and never clears one. A URL that has stopped answering leaves a working connection
 * working, and records only that the confirmation is now old.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SsoWatchUnit {

    /**
     * Read smallest first. The threshold warned about is the smallest one in this list that still covers how many days
     * remain and has not itself already been warned about, so a credential first seen inside a tighter window fires
     * that tighter warning directly rather than the loosest one it also happens to satisfy - a credential minted with
     * three days left warns once, at the 7 day threshold, rather than warning at 30 on the day it is first seen and
     * warning again at 7 the next morning, which is what a largest-first read of this same list produced. A credential
     * that has already earned the 7 day warning never gets re-sent the 30 day one on a clock glitch, because 30 is
     * never tighter than an already-warned 7. Adding a third threshold is one edit here; "then stop" falls out of the
     * list being exhausted rather than being written twice.
     *
     * <p>
     * The 30 written here also appears in two frontend surfaces, and the two forms are not identical: this sweep
     * truncates with {@link ChronoUnit#DAYS}, while the other two compare instants directly, so a credential between 30
     * days and 30 days plus a few hours from expiring is warned about here before any console chip would show it as
     * inside the window. That gap is tolerable rather than a bug to close: this is a once-daily background tick, not a
     * live view, and the chip and the mail agreeing to the hour buys nothing a member would notice against three
     * independent places having to agree on one comparison's exact semantics.
     */
    private static final List<Integer> EXPIRY_WARNING_THRESHOLDS_DAYS = List.of(7, 30);

    private static final String SSO_WRITE_PERMISSION_CODE = SsoAccess.WRITE.code();

    private static final String EXPIRY_WARNING_TEMPLATE = "sso-credential-expiring";

    private static final String CONNECTION_URL_TEMPLATE = "%s/settings/organization/login-methods/%s";

    private static final DateTimeFormatter EXPIRES_ON = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
            .withZone(ZoneOffset.UTC);

    private final SsoConnectionStore repository;
    private final SamlMetadataDocuments source;
    private final PermissionHolders permissionHolders;
    private final CommunicationPort communicationPort;
    private final PublicUrls publicUrlProperties;
    private final Clock clock;

    public void check(String organizationId) {

        var now = clock.instant();
        for (var connection : repository.findByOrganizationId(organizationId)) {
            if (enabled(connection) && connection.getSamlMetadataUrl() != null) {
                checkMetadata(connection, organizationId, now);
            }
            checkExpiry(connection, organizationId, now);
        }
    }

    private void checkMetadata(SsoConnectionRecord connection, String organizationId, Instant now) {

        var url = connection.getSamlMetadataUrl();
        var answered = source.fetch(url).isPresent();
        repository.stampMetadataCheck(MetadataCheckUpdate.builder().organizationId(organizationId)
                .connectionId(connection.getId()).url(url).reachable(answered).build(), now);
    }

    /**
     * The second question this watch asks: whether the OIDC credential named by {@code oidcSecretExpiry} /
     * {@code oidcSecretExpiresAt} is now close enough to expiring to cross one of
     * {@link #EXPIRY_WARNING_THRESHOLDS_DAYS} that has not already been warned about.
     *
     * <p>
     * Asked of every connection regardless of {@link #enabled}, unlike the metadata question above: a credential can be
     * minted, and start its countdown to expiry, before an administrator finishes turning the connection on, and there
     * is no reason to let that ordering silently swallow the only warning that credential will ever get.
     *
     * <p>
     * {@code NEVER_EXPIRES} and {@code UNKNOWN} both say nothing to warn about - the first because there is genuinely
     * nothing to watch, the second because axonia was never told a date to watch it against.
     *
     * <p>
     * A negative day count says nothing either, and that is a <strong>gap, not a handover</strong>. This warning is
     * about time still left to act, so it has nothing to say once there is none; but nothing else says anything either.
     * Nothing here marks the lapse as a lapse, and once the count actually goes negative nothing is sent at all. There
     * is one arithmetical edge rather than an intended message: {@link ChronoUnit#DAYS} truncates toward zero, so an
     * expiry up to roughly 24 hours in the past still counts as 0 days remaining and passes the guard below, and a
     * connection that had not yet earned its 7 day warning - one minted close to its own expiry date - can receive that
     * warning just after the secret stopped working. After that the last thing an administrator hears about a
     * credential is that 7 day mail, and the fact lives only on surfaces somebody has to open: the connection page's
     * own {@code Secret expired} chip and the sign-in test step's. An administrator who does not open the console
     * learns that sign-in has stopped working from whoever could not sign in.
     *
     * <p>
     * Closing it means a message this unit does not have the shape for. The thresholds above fire once each on the way
     * down to zero; a lapsed credential is a standing condition rather than a threshold crossed, so re-using them would
     * either say it once and never again or say it every morning until somebody rotates the secret, and choosing
     * between those is a product decision nobody has made.
     */
    private void checkExpiry(SsoConnectionRecord connection, String organizationId, Instant now) {

        if (connection.getOidcSecretExpiry() != SecretExpiry.DATED) {
            return;
        }
        var expiresAt = connection.getOidcSecretExpiresAt();
        if (expiresAt == null) {
            return;
        }
        var daysRemaining = ChronoUnit.DAYS.between(now, expiresAt);
        if (daysRemaining < 0) {
            return;
        }
        var alreadyWarned = connection.getExpiryWarnedThresholdDays();
        for (var threshold : EXPIRY_WARNING_THRESHOLDS_DAYS) {
            if (daysRemaining <= threshold && (alreadyWarned == null || threshold < alreadyWarned)) {
                warn(connection, organizationId, threshold, daysRemaining);
                return;
            }
        }
    }

    /**
     * Stamps the threshold regardless of whether anybody actually receives the warning, so that an organization with
     * nobody currently holding {@code sso:write} does not turn this into the same daily repeat the threshold rule
     * exists to stop - only aimed at a log line instead of an inbox. Logs rather than enqueuing to an empty recipient
     * list, the way {@code RoundupProducer} logs a roundup that reached nobody instead of enqueuing one for nobody.
     */
    private void warn(SsoConnectionRecord connection, String organizationId, int threshold, long daysRemaining) {

        var recipients = permissionHolders.userIdsWith(organizationId, SSO_WRITE_PERMISSION_CODE);
        repository.stampExpiryWarning(organizationId, connection.getId(), threshold);
        if (recipients.isEmpty()) {
            log.warn(
                    "SSO credential expiry warning for connection {} in organization {} reached nobody: no holder of {}",
                    connection.getId(), organizationId, SSO_WRITE_PERMISSION_CODE);
            return;
        }
        communicationPort.enqueue(OutboundMessage.builder().type(BrokerMessages.SSO_CREDENTIAL_EXPIRING)
                .subjectRef(String.valueOf(connection.getId())).recipientUserIds(recipients)
                .template(EXPIRY_WARNING_TEMPLATE).facts(facts(connection, daysRemaining)).build());
    }

    /**
     * {@code sessionTitle} and {@code connectionName} carry the same value, the connection's own display name,
     * deliberately: {@code _shell.html}'s shared {@code h1} reads {@code sessionTitle} and
     * {@code NotificationEntryBuilders} reads it for the in-app panel headline, while this template's own subject and
     * {@code .txt} body read {@code connectionName} directly. Nothing else keeps those two headers from disagreeing.
     */
    private Map<String, Object> facts(SsoConnectionRecord connection, long daysRemaining) {

        var name = connection.getDisplayName();
        return Map.of("connectionName", name, "sessionTitle", name, "providerName", providerName(connection),
                "expiresOn", EXPIRES_ON.format(connection.getOidcSecretExpiresAt()), "daysRemaining",
                Math.toIntExact(daysRemaining), "connectionUrl", connectionUrl(connection));
    }

    private String connectionUrl(SsoConnectionRecord connection) {

        return CONNECTION_URL_TEMPLATE.formatted(publicUrlProperties.publicBaseUrl(), connection.getId());
    }

    /**
     * The same catalogue the console's own {@code providerLabel} names a connection by (see
     * {@code frontend/src/cloud/features/sso/domain/provider-catalogue.ts}), kept in agreement by hand rather than by a
     * shared source: a warning that called a customer's Entra connection "Generic OIDC" would read as a different,
     * unconfigured connection to the administrator who set it up.
     */
    private static String providerName(SsoConnectionRecord connection) {

        var provider = connection.getProvider();
        if (provider.federatesMicrosoftDirectory()) {
            return "Microsoft Entra ID";
        }
        if (provider == IdpProvider.OKTA) {
            return "Okta";
        }
        if (provider == IdpProvider.GOOGLE) {
            return "Google Workspace";
        }
        return "Generic OIDC";
    }

    /**
     * Only an ENABLED connection is swept. A DRAFT is one Keycloak has never been told about, so nothing is validating
     * anything against its descriptor URL and there is no rotation to watch; stamping one reachable would put a green
     * "Metadata confirmed" on the console beside a connection that signs nobody in, which reads as a working connection
     * and is the opposite of what a DRAFT is. A draft that becomes ENABLED is stamped by its own write, through
     * {@code SsoConnectionService#withDescriptor}, so nothing is lost by leaving it alone until then.
     *
     * <p>
     * The test is <strong>ENABLED</strong> rather than "not DRAFT", so {@code DISABLED} is excluded too. That is inert
     * today, because nothing writes that status to any row, and it is the right way round to be wrong: a status this
     * sweep has never heard of is one it should not be stamping freshness for.
     *
     * <p>
     * <strong>One case sits between this filter and the re-arm rule in {@code SamlMetadataUrlSource#confirmedBefore},
     * and it is closed from the console rather than here.</strong> A SAML connection resting on a descriptor URL with
     * <em>no</em> pasted document has nothing to broker from when a save's fetch fails -
     * {@code SsoProviderConfigMapper#isSamlDraft} is asked of the resolved config and finds no document - so that save
     * leaves it a DRAFT. This sweep then skips it, so its freshness columns freeze where they are, so it can never earn
     * the {@code metadata_confirmed_at} the re-arm rule reads. That case is <em>reachable now</em>: the console's Entra
     * SAML tile creates a connection from a directory id and an application id and no document at all, which is exactly
     * this shape whenever SAML sign-on has not been finished at the provider yet. What closes it is a console gesture,
     * not a change here - the Connect step's freshness verdict carries a re-check that re-drives
     * {@code SsoConnectionService#update} with an empty provider configuration, so
     * {@code SamlMetadataUrlSource#resolvedInto} re-derives the same address from the stored ids and asks it again. A
     * DRAFT whose address has started answering is parsed, bound and brokered by that write; one whose address is still
     * down records that it was asked and changes nothing else.
     *
     * <p>
     * <strong>Sweeping a DRAFT that holds a URL was the obvious fix, and is the rejected one.</strong> This sweep
     * stamps freshness and nothing more: it cannot write {@code idpEntityId} or {@code singleSignOnServiceUrl} and it
     * cannot activate anything. Stamping such a row reachable would paint a green "Metadata confirmed" on the console
     * beside a connection that signs nobody in, which is the exact reading the first paragraph above refuses - and it
     * would not close the loop either, because the connection would still need a write before anybody could sign in
     * through it. The loop closes at the write, so that is where the gesture was put.
     */
    private static boolean enabled(SsoConnectionRecord connection) {

        return connection.getStatus() == SsoConnectionStatus.ENABLED;
    }
}
