package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.broker.api.ConnectionReadiness;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.ConnectionRouting.RoutePlanRequest;
import dev.axonia.broker.application.EntraTenantGuard.TenantUpdate;
import dev.axonia.broker.application.SamlMetadataUrlSource.ResolvedSamlMetadata;
import dev.axonia.broker.application.SamlMetadataUrlSource.SamlMetadataRequest;
import dev.axonia.broker.application.port.out.AliasExclusivity;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerConnectionSpec;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRerouteSpec;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheckSpec;
import dev.axonia.broker.application.port.out.OpenIdDiscovery;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.ConnectionHandover;
import dev.axonia.broker.domain.ConnectionRoute;
import dev.axonia.broker.domain.ConnectionTestFailure;
import dev.axonia.broker.domain.LiveConnectionGuard;
import dev.axonia.broker.domain.OidcCredentialSource;
import dev.axonia.broker.domain.OidcIssuerSource;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.broker.domain.SsoAliases;
import dev.axonia.broker.domain.SsoConnection;
import dev.axonia.broker.domain.SsoConnectionHealth;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.DirectoryGroupKeys;
import dev.axonia.identity.api.GraphConsent;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

/**
 * Domain service for self-service SSO connection management.
 *
 * <p>
 * Every method gates on {@code sso:read} (reads) or {@code sso:write} (mutations) on the {@link AuthorizationGate}
 * before touching the repository or the identity broker. On create/update the entity is persisted as {@code DRAFT}
 * first, then the broker is called, and only on broker success is the status flipped to {@code ENABLED} - keeping the
 * DB and Keycloak in sync.
 *
 * <p>
 * Uses {@link ClaimsReader} for Organization resolution.
 *
 * <p>
 * Secrets (OIDC client secret, SAML signing keys) are never persisted to the database. They are extracted from the
 * request, placed into the {@link BrokerConnectionSpec#providerConfig()} map, and passed directly to Keycloak. The two
 * exceptions are not exceptions to that rule: {@code oidc_issuer} and {@code saml_sso_url} are kept on the row because
 * {@link ConnectionIssuerCheck} has to be able to run again later, and both are addresses a customer's own users are
 * sent to rather than anything that authenticates.
 *
 * <p>
 * Email domains are the one field the entity and the broker deliberately disagree about. The row keeps what the
 * administrator typed, so the UI can show which domains are still unproved; only the subset that has seen a DNS TXT
 * record is ever handed to Keycloak, because a domain there is a login-time routing capability over a namespace nobody
 * checked the tenant owns. Which domains those are, which alias each of them routes to, and which aliases the write
 * retires is {@link ConnectionRouting}'s to decide.
 */
@Service
@RequiredArgsConstructor
public class SsoConnectionService {

    private final SsoConnectionStore repository;
    private final IdentityBrokerAdmin identityBrokerAdmin;
    private final AuthorizationGate gate;
    private final ClaimsReader claimsReader;
    private final DirectoryGroupKeys directoryGroupRekeyer;
    private final EntraTenantGuard entraTenantGuard;
    private final EntraConsentAssembler consentAssembler;
    private final AliasExclusivity duplicateAliasGuard;
    private final ConnectionRouting routing;
    private final EmailDomainClaims emailDomainClaims;
    private final ConnectionTestTickets tickets;
    private final ConnectionTestVerdict testVerdict;
    private final ConnectionIssuerCheck issuerCheck;
    private final SamlMetadataUrlSource samlMetadataUrlSource;
    private final OpenIdDiscovery discovery;
    private final SuccessionService successions;
    private final Clock clock;

    // Stateless; no Spring dependencies - instantiated directly rather than injected.
    private final SamlMetadataParser samlMetadataParser = new SamlMetadataParser();
    private final SsoProviderConfigMapper providerConfigMapper = new SsoProviderConfigMapper();

    /** Lists all SSO connections for the caller's Organization. */
    @Transactional(readOnly = true)
    public List<SsoConnection> list() {

        gate.requirePermission(SsoAccess.READ);
        return repository.findByOrganizationId(claimsReader.read().organizationId()).stream().map(this::toModel)
                .toList();
    }

    /** Reads one SSO connection owned by the caller's Organization. */
    @Transactional(readOnly = true)
    public SsoConnection one(Long id) {

        gate.requirePermission(SsoAccess.READ);
        return toModel(requireOwned(id, claimsReader.read().organizationId()));
    }

    /**
     * Creates a new SSO connection.
     *
     * <p>
     * Flow: persist as {@code DRAFT} → call broker → flip to {@code ENABLED}. On broker failure the transaction rolls
     * back and no row is committed.
     *
     * <p>
     * A SAML request with no metadata XML is saved as a DRAFT and returns before the broker is called; the broker path
     * below runs only once metadata is present.
     *
     * <p>
     * {@link OidcIssuerSource#resolvedInto} runs first, and has to: it is what puts the derived issuer of a
     * Microsoft-directory provider into the config, and all three of the calls below - the broker map, the stored
     * {@code ProviderAddress} and {@link EntraTenantGuard} - read the issuer back out of that same config.
     *
     * <p>
     * The generated alias belongs to no row of ours yet, so {@link ConnectionRouting#planForCreate} names no
     * {@code ownedAliases} at all and an alias that already exists in the realm is refused rather than overwritten.
     */
    @Transactional
    public SsoConnection create(CreateSsoConnectionRequest r) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = claimsReader.read().organizationId();
        var alias = SsoAliases.forNewConnection(organizationId, r.displayName());
        var descriptor = samlMetadataUrlSource.resolvedInto(SamlMetadataRequest.builder().provider(r.provider())
                .protocol(r.protocol()).aadTenantId(r.aadTenantId()).config(r.providerConfig()).build());

        if (SsoProviderConfigMapper.isSamlDraft(r.protocol(), descriptor.config())) {
            routing.lockForNewConnection(organizationId);
            return toModel(
                    repository
                            .save(issuerCheck
                                    .stamped(
                                            withDescriptor(
                                                    SsoConnectionRecord.builder().organizationId(organizationId)
                                                            .protocol(r.protocol()).displayName(r.displayName())
                                                            .status(SsoConnectionStatus.DRAFT)
                                                            .emailDomains(r.emailDomains()).keycloakIdpAlias(alias)
                                                            .provider(r.provider())
                                                            .aadTenantId(entraTenantGuard.draftTenant(r.provider(),
                                                                    r.aadTenantId()))
                                                            .samlTrustRoot(null).build(),
                                                    descriptor))));
        }

        var config = OidcIssuerSource.resolvedInto(r.provider(), r.protocol(), r.aadTenantId(), descriptor.config());
        var trustRoot = SsoProviderConfigMapper.trustRootOf(r.protocol(), config);
        var providerConfig = providerConfigMapper.toBrokerConfig(r.protocol(), config,
                OidcBrokerEndpoints.discover(discovery, r.protocol(), config));
        var address = providerConfigMapper.addressOf(r.protocol(), config);
        var aadTenantId = entraTenantGuard.validatedTenantForCreate(r.provider(), r.aadTenantId(), r.protocol(),
                config);

        routing.lockForNewConnection(organizationId);
        var draft = saveClaimingTenant(
                OidcCredentialSource.recordedOn(
                        withDescriptor(SsoConnectionRecord.builder().organizationId(organizationId)
                                .protocol(r.protocol()).displayName(r.displayName()).status(SsoConnectionStatus.DRAFT)
                                .emailDomains(r.emailDomains()).keycloakIdpAlias(alias).provider(r.provider())
                                .aadTenantId(aadTenantId).oidcIssuer(address.oidcIssuer())
                                .samlSsoUrl(address.samlSsoUrl()).samlTrustRoot(trustRoot).build(), descriptor),
                        r.protocol(), config));

        directoryGroupRekeyer.rekeyTo(organizationId, r.provider());

        var routePlan = RoutePlanRequest.of(draft.getId(), organizationId, alias, r.emailDomains());
        var plan = routing.planForCreate(routePlan);
        routing.persist(routePlan, plan.routes());
        identityBrokerAdmin.upsertConnection(BrokerConnectionSpec.builder().organizationId(organizationId)
                .baseAlias(alias).routes(plan.routes()).retiredAliases(plan.retiredAliases()).protocol(r.protocol())
                .displayName(r.displayName()).organizationDomains(plan.organizationDomains())
                .provedByRecord(plan.provedByRecord()).provider(r.provider()).providerConfig(providerConfig)
                .ownedAliases(plan.ownedAliases()).build());

        return toModel(saveEnabledClaimingTenant(issuerCheck.stamped(consentAssembler
                .withConsent(draft.toBuilder().status(SsoConnectionStatus.ENABLED).health(SsoConnectionHealth.HEALTHY)
                        .healthDetail(null).healthCheckedAt(Instant.now()).build())),
                alias, aadTenantId));
    }

    /**
     * Updates an existing SSO connection.
     *
     * <p>
     * Flow: mark as {@code DRAFT} → call broker → flip back to {@code ENABLED}.
     *
     * <p>
     * A SAML request with no metadata XML is saved as a DRAFT and returns before the broker is called; the broker path
     * below runs only once metadata is present. It leaves the connection's {@code sso_connection_domain} rows exactly
     * as they were, deliberately: those rows record what Keycloak is currently serving, and this branch changes nothing
     * in Keycloak. Dropping a row here would take its domain out of the Organization's reconciled domain list on some
     * sibling connection's next write, and Keycloak would stop routing a domain this connection, unchanged in Keycloak,
     * still serves. The cost is that a domain removed on a draft save keeps occupying the Organization's domain list
     * until this connection is brokered again, at which point {@link ConnectionRouting} retires the alias and drops the
     * row together.
     *
     * <p>
     * That branch does clear {@code samlSsoUrl}, and the asymmetry with the routing rows above is deliberate. Those
     * rows record what Keycloak is currently serving, which this branch does not touch; {@code samlSsoUrl} records what
     * metadata this connection holds, which is exactly what this branch takes away. Carrying it across would leave the
     * row asserting a checked issuer and a completed handover - two of the console's five ticks - for a document the
     * connection no longer has, which is the precise lie the whole derivation exists to stop telling.
     * {@link ConnectionIssuerCheck#stamped} then re-reads the cleared value in the same write, so the verdict and the
     * fact it rests on can never disagree.
     *
     * <p>
     * <strong>An ENABLED connection never reaches that branch.</strong>
     * {@link LiveConnectionGuard#requireSomethingToBrokerFrom} refuses the write instead, because taking the document
     * away from a connection that is signing people in leaves it with nothing to rebuild from and does not stop
     * Keycloak serving it. So what the branch actually handles is a row that was never brokered, and the
     * {@code samlSsoUrl} it clears is one only a status this rule leaves alone can still be holding.
     *
     * <p>
     * The issuer of a Microsoft-directory provider is derived here as it is on create, but from
     * {@link EntraTenantGuard#effectiveTenantId} rather than from the body alone. A body carrying no
     * {@code aadTenantId} means "leave the tenant unchanged", so the address has to be derived from the stored one;
     * deriving from the body alone would blank the issuer of every update that did not restate the directory, and
     * {@link EntraTenantGuard} would then refuse the write.
     *
     * <p>
     * Owning the row is necessary but not sufficient: a legacy alias two Organizations both hold names one realm-global
     * provider that both of them own a row for, so {@link AliasExclusivity} refuses the whole update rather than let
     * either side rewrite the other's identity provider. It is asked once per alias the connection holds - its base
     * alias and every alias its routes carry - because each of those is a separate realm-global name this write can
     * reach. It runs ahead of the DRAFT branch, not just ahead of the broker call, because that branch is one metadata
     * field away from brokering the very same ambiguous alias.
     *
     * <p>
     * Both write paths re-derive {@code tenantProvedAt} through {@link EntraTenantProof#provedAtAfter}, which drops it
     * whenever the connection is repointed at a different Microsoft tenant. Carrying the stamp across would let an
     * Organization prove ownership of its own directory and then spend that proof on somebody else's. The same repoint
     * takes down every email domain this connection vouched for, through {@link EmailDomainClaims#revokeVouchedBy} - a
     * vouched domain that outlived the stamp it rests on is that exploit again, one table over. That revocation runs
     * before {@link ConnectionRouting#planForUpdate}, so the plan below reads the reduced verified set and stops
     * routing those domains in this same transaction rather than one edit later.
     *
     * <p>
     * The same write records the trust root, and a SAML proof does not outlive its root: a connection proved on
     * Microsoft's downloaded keys that is saved back onto a pasted certificate loses the stamp and the domains it
     * vouched for, exactly as a repoint does.
     */
    @Transactional
    public SsoConnection update(Long id, UpdateSsoConnectionRequest r) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = claimsReader.read().organizationId();
        var entity = requireOwned(id, organizationId);
        requireSoleHolderOfEveryAlias(entity);
        // The same refusal updateDetails makes, and for the same reason: this path carries email domains too, and
        // retiring an alias deletes the identity provider and every federated_identity row on it. Guarding only the
        // narrower route would leave the wider one open.
        successions.refuseIfPredecessorLosesADomain(entity, r.emailDomains());
        var protocol = entity.getProtocol();
        var provider = r.provider() != null ? r.provider() : entity.getProvider();
        var effectiveTenant = EntraTenantGuard.effectiveTenantId(r.aadTenantId(), entity.getAadTenantId());
        var descriptor = samlMetadataUrlSource.resolvedInto(SamlMetadataRequest.builder().provider(provider)
                .protocol(protocol).aadTenantId(effectiveTenant).storedApplicationId(entity.getProviderClientId())
                .storedMetadataUrl(entity.getSamlMetadataUrl())
                .storedMetadataConfirmedAt(entity.getMetadataConfirmedAt()).config(r.providerConfig()).build());

        if (SsoProviderConfigMapper.isSamlDraft(protocol, descriptor.config())) {
            LiveConnectionGuard.requireSomethingToBrokerFrom(entity);
            var draftTenant = entraTenantGuard.draftTenant(provider, effectiveTenant);
            var draftProvedAt = provedAtAfterRepointing(entity, draftTenant, null);
            return toModel(
                    repository.save(issuerCheck.stamped(withDescriptor(
                            entity.toBuilder().displayName(r.displayName()).status(SsoConnectionStatus.DRAFT)
                                    .emailDomains(r.emailDomains()).provider(provider).aadTenantId(draftTenant)
                                    .tenantProvedAt(draftProvedAt).samlSsoUrl(null).samlTrustRoot(null).build(),
                            descriptor))));
        }

        var config = OidcIssuerSource.resolvedInto(provider, protocol, effectiveTenant, descriptor.config());
        var trustRoot = SsoProviderConfigMapper.trustRootOf(protocol, config);
        var providerConfig = providerConfigMapper.toBrokerConfig(protocol, config,
                OidcBrokerEndpoints.discover(discovery, protocol, config));
        var address = providerConfigMapper.addressOf(protocol, config);
        var aadTenantId = entraTenantGuard.validatedTenantForUpdate(TenantUpdate.builder().provider(provider)
                .requestedProvider(r.provider()).requestedTenantId(r.aadTenantId())
                .storedTenantId(entity.getAadTenantId()).protocol(protocol).config(config).build());

        var provedAt = provedAtAfterRepointing(entity, aadTenantId, trustRoot);

        var draft = saveClaimingTenant(
                OidcCredentialSource.recordedOn(
                        withDescriptor(entity.toBuilder().displayName(r.displayName()).status(SsoConnectionStatus.DRAFT)
                                .emailDomains(r.emailDomains()).provider(provider).aadTenantId(aadTenantId)
                                .tenantProvedAt(provedAt).oidcIssuer(address.oidcIssuer())
                                .samlSsoUrl(address.samlSsoUrl()).samlTrustRoot(trustRoot).build(), descriptor),
                        protocol, config));

        directoryGroupRekeyer.rekeyTo(organizationId, provider);

        var routePlan = RoutePlanRequest.updating(entity, r.emailDomains());
        var plan = routing.planForUpdate(routePlan);
        routing.persist(routePlan, plan.routes());
        var succession = DeclaredSuccession.on(entity, organizationId, repository);
        identityBrokerAdmin.upsertConnection(BrokerConnectionSpec.builder().organizationId(organizationId)
                .baseAlias(entity.getKeycloakIdpAlias()).routes(plan.routes()).retiredAliases(plan.retiredAliases())
                .protocol(protocol).displayName(r.displayName()).organizationDomains(plan.organizationDomains())
                .provedByRecord(plan.provedByRecord()).provider(provider).providerConfig(providerConfig)
                .ownedAliases(plan.ownedAliases()).succeedsBaseAlias(succession.predecessorBaseAlias())
                .successionUntil(succession.until()).build());

        return toModel(saveEnabledClaimingTenant(
                issuerCheck.stamped(consentAssembler.withConsent(
                        draft.toBuilder().status(SsoConnectionStatus.ENABLED).health(SsoConnectionHealth.HEALTHY)
                                .healthDetail(null).healthCheckedAt(Instant.now()).build())),
                entity.getKeycloakIdpAlias(), aadTenantId));
    }

    /**
     * Updates the two fields of a connection that are the customer's own words: its name and the domains it declares.
     *
     * <p>
     * Its reason for existing is that {@link #update} cannot serve either of them. That path replaces the whole
     * connection and therefore demands the provider credential, which is write-only and never returned, so an
     * administrator with a typo in a name or a freshly proved domain to declare had no way to reach it. Without this,
     * no connection created through the console could ever declare a domain, and therefore none could ever route
     * anybody: routing is the intersection of what the customer declares with what the Organization has proved, and
     * only one half of that had an owner.
     *
     * <p>
     * The declaration goes through {@link ConnectionRouting} exactly as {@link #update}'s does, because writing the
     * column alone would leave {@code sso_connection_domain} describing the previous declaration and reproduce the same
     * bug one layer down. What it does not do is call {@link IdentityBrokerAdmin#upsertConnection}: that write carries
     * the provider configuration, and a caller with no credential would replace the customer's stored one with an empty
     * map. {@link IdentityBrokerAdmin#rerouteConnection} is the narrow write that exists for this, and a route needing
     * a provider nobody has created - which is what declaring a <em>second</em> domain needs - is served by copying the
     * connection's own provider rather than refused. It still refuses where there is no usable source: a connection
     * with no provider at all, and an OIDC connection, whose client secret the broker will not read back to be copied.
     *
     * <p>
     * The connection's succession travels with the write even though nothing here changes it. A reroute takes the
     * {@code axonia.succeeds*} keys off any provider whose spec declares none, which is what closing a window needs, so
     * a rename that passed nothing would strip a live succession off Keycloak while the row went on declaring it.
     *
     * <p>
     * Nothing here touches a tick. The issuer verdict, the callback handover, the stored SAML address, the health stamp
     * and the last test are all evidence about the provider, and neither renaming a connection nor declaring a domain
     * is evidence about anything. That is also why the status is left alone: this path never brokers a new provider, so
     * there is no DRAFT window to pass through.
     */
    @Transactional
    public SsoConnection updateDetails(Long id, UpdateConnectionDetailsRequest r) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = claimsReader.read().organizationId();
        var entity = requireOwned(id, organizationId);
        requireSoleHolderOfEveryAlias(entity);
        // Removing a domain deletes its Keycloak identity provider, and with it every federated_identity row hanging
        // off that alias. Those links are what a succession matches against: take them away and the rest of the
        // customer's tail arrives as new people, silently.
        successions.refuseIfPredecessorLosesADomain(entity, r.emailDomains());

        var alias = entity.getKeycloakIdpAlias();
        var routePlan = RoutePlanRequest.updating(entity, r.emailDomains());
        var plan = routing.planForUpdate(routePlan);
        routing.persist(routePlan, plan.routes());
        var succession = DeclaredSuccession.on(entity, organizationId, repository);
        identityBrokerAdmin.rerouteConnection(BrokerRerouteSpec.builder().organizationId(organizationId)
                .protocol(entity.getProtocol()).provider(entity.getProvider()).baseAlias(alias).routes(plan.routes())
                .retiredAliases(plan.retiredAliases()).organizationDomains(plan.organizationDomains())
                .provedByRecord(plan.provedByRecord()).ownedAliases(plan.ownedAliases()).displayName(r.displayName())
                .succeedsBaseAlias(succession.predecessorBaseAlias()).successionUntil(succession.until()).build());

        return toModel(repository
                .save(entity.toBuilder().displayName(r.displayName()).emailDomains(r.emailDomains()).build()));
    }

    /**
     * Re-runs the broker verification checks for an existing connection and persists the outcome. Health is diagnostic:
     * an UNHEALTHY connection keeps authenticating (email and display name still flow) and keeps its status; only the
     * health fields change.
     *
     * <p>
     * The routes handed to verification are the ones {@link ConnectionRouting} would provision from the same verified
     * domains, so the check asserts exactly what a write would have produced and cannot drift from it. That matters
     * most here: this is the button an administrator presses once a DNS record has propagated, which is the moment a
     * second domain becomes routable and the connection's earlier write stopped covering everything it claims.
     */
    @Transactional
    public SsoConnection verify(Long id) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = claimsReader.read().organizationId();
        var entity = requireOwned(id, organizationId);
        var alias = entity.getKeycloakIdpAlias();
        var succession = DeclaredSuccession.on(entity, organizationId, repository);
        var check = identityBrokerAdmin.verifyConnection(ConnectionCheckSpec.builder().organizationId(organizationId)
                .baseAlias(alias)
                .routes(routing.routesOf(RoutePlanRequest.of(id, organizationId, alias, emailDomainsOf(entity))))
                .protocol(entity.getProtocol()).provider(entity.getProvider()).samlTrustRoot(entity.getSamlTrustRoot())
                .samlMetadataUrl(entity.getSamlMetadataUrl()).succeedsBaseAlias(succession.predecessorBaseAlias())
                .successionUntil(succession.until()).build());
        var health = SsoConnectionHealth.ofCheck(check.healthy());
        return toModel(repository.save(consentAssembler.withConsent(entity.toBuilder().health(health)
                .healthDetail(check.detail()).healthCheckedAt(Instant.now()).build())));
    }

    /**
     * Re-reads admin consent for the connection's Entra tenant. Available in every status, unlike
     * {@link #verify(Long)}: consent is a property of the customer's tenant rather than of the broker connection, and a
     * DRAFT already carries the tenant it would be checked against.
     */
    @Transactional
    public SsoConnection checkGraphConsent(Long id) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = claimsReader.read().organizationId();
        return toModel(repository.save(consentAssembler.withConsent(requireOwned(id, organizationId))));
    }

    /**
     * Re-runs the issuer check and persists what it found. Available in every status, like
     * {@link #checkGraphConsent(Long)} and unlike {@link #verify(Long)}: it asks the customer's own provider rather
     * than the broker, and a DRAFT already carries the issuer it would be asked about. That is when it is most useful,
     * because an administrator is mid-setup and a typed issuer is exactly the thing they are trying to get right.
     *
     * <p>
     * A run that learns nothing changes nothing. An unreachable provider is a {@code false} verdict rather than an
     * error - the check ran and nothing usable answered - while a connection with no issuer recorded at all leaves the
     * stored verdict exactly as it was, because nothing was asked. Neither ever throws at the caller: this is a button
     * in a setup walk, and a customer's provider being down is not this application failing.
     */
    @Transactional
    public SsoConnection checkIssuer(Long id) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = claimsReader.read().organizationId();
        return toModel(repository.save(issuerCheck.stamped(requireOwned(id, organizationId))));
    }

    /**
     * Removes the SSO connection from the broker and deletes the DB row.
     *
     * <p>
     * The broker removal is attempted first; if it throws the deletion is aborted. If the broker removal succeeds but
     * the delete throws the row is left orphaned, which is accepted.
     *
     * <p>
     * Every alias the connection holds is removed, not only its base one, because a fanned-out connection provisioned
     * one identity provider per domain and leaving the derived ones behind would leave real login routes pointing at a
     * connection nobody owns any more.
     *
     * <p>
     * A legacy alias two Organizations both hold is refused outright by {@link AliasExclusivity}, asked once per alias:
     * the removal names a realm-global provider the other Organization is signing in through, and owning a row carrying
     * that alias is true of both of them.
     *
     * <p>
     * Every email domain the connection vouched for is un-verified too, for the reason a repoint un-verifies them: a
     * directory proof rests on this row's tenant stamp, and deleting the row takes that stamp away as surely as
     * repointing it does. It runs after {@link AliasExclusivity}, so a delete this method refuses revokes nothing, and
     * inside the same transaction as the deletion, so no committed state ever has a vouched domain outliving the
     * connection that vouched for it. {@link EmailDomainClaims#revokeVouchedBy} records why this is application logic
     * rather than an {@code ON DELETE} action on a foreign key.
     *
     * <p>
     * A connection another one's succession still names is refused outright, and refused first. The migration's
     * {@code ON DELETE RESTRICT} would refuse it too, but only after {@link IdentityBrokerAdmin#removeConnection} had
     * already destroyed every identity provider this connection holds and every {@code federated_identity} row on them
     * - the very evidence the succession matches against. The database rolls back and Keycloak does not, so the order
     * of these two lines is the whole guard.
     *
     * <p>
     * This is not the only {@link IdentityBrokerAdmin#removeConnection} in the class. The other is
     * {@link #removeBrokerQuietly}, which is reached from a failed save's tenant-conflict compensation rather than from
     * a delete; it carries the same refusal, and its javadoc says why it answers by leaving an orphan rather than by
     * throwing.
     */
    @Transactional
    public void delete(Long id) {

        gate.requirePermission(SsoAccess.WRITE);
        var organizationId = claimsReader.read().organizationId();
        var entity = requireOwned(id, organizationId);
        routing.lockOrganization(organizationId);
        // Before the broker, not after it. The foreign key would refuse this deletion too, but only once every one of
        // this connection's identity providers - and every federated_identity row on them - was already destroyed.
        successions.refuseIfASuccessionNamesThisPredecessor(entity);
        requireSoleHolderOfEveryAlias(entity);
        var aliases = routing.aliasesToRemoveWith(entity);
        emailDomainClaims.revokeVouchedBy(organizationId, id);
        identityBrokerAdmin.removeConnection(organizationId, aliases);
        routing.forget(id);
        repository.deleteById(id);
    }

    /**
     * Parses a SAML IdP metadata XML document and returns the extracted fields, so that a pasted document can be read
     * back before it is saved. Nothing here writes and nothing is pre-filled from the answer: the fields are shown as a
     * preview of the paste the caller already holds, and that same paste is what a following update carries. Requires
     * write because reading a document that is about to be stored is a mutation precursor, and because the parser is
     * reachable only from the flow that stores one.
     */
    public ParsedSamlFields parseMetadata(String xml) {

        gate.requirePermission(SsoAccess.WRITE);
        var m = samlMetadataParser.parse(xml);
        return new ParsedSamlFields(m.entityId(), m.ssoUrl(), m.signingCertificates());
    }

    /**
     * Mints a single-use ticket authorising one brokered sign-in test of one of this connection's routes. {@code alias}
     * is the route's Keycloak alias; absent or null means the connection's base alias. Whether the alias is one this
     * connection routes is {@link ConnectionTestTickets#mint}'s to decide.
     *
     * <p>
     * Deliberately carries no {@code @Transactional}: {@link ConnectionTestTickets#mint} enters
     * {@link dev.axonia.shared.api.tenancy.OrganizationScope#runAs} to write the row, and an annotation here would open
     * the transaction around that call rather than inside it - {@code app.current_org} is chosen when a transaction
     * acquires its connection, so the scope would be ignored and Postgres would reject the row.
     */
    public TestTicket mintTestTicket(Long id, String alias) {

        gate.requirePermission(SsoAccess.WRITE);
        var minted = tickets.mint(claimsReader.read().organizationId(), id, alias);
        return new TestTicket(minted.plaintext(), minted.expiresAt());
    }

    /**
     * Spends the ticket and records what the sign-in test found. Unauthenticated by design: the ticket is the
     * authorisation, for the ordering reason in {@link ConnectionTestTickets}, so there is no gate to call here and no
     * Organization in scope to read one from.
     *
     * <p>
     * Which connection the verdict lands on comes from the ticket alone. The id on the request path is the route's
     * shape alone; it is chosen by a caller holding no standing at all.
     *
     * <p>
     * No {@code @Transactional}, for the same reason {@link #mintTestTicket} carries none:
     * {@link ConnectionTestVerdict} writes inside {@code runAs}.
     */
    public void recordTestResult(String ticket, String token, String failureDetail) {

        var redeemed = tickets.redeem(ticket)
                .orElseThrow(() -> new NotFoundException("This test link is no longer valid."));
        testVerdict.record(redeemed, token, failureDetail);
    }

    /** The plaintext ticket and when it stops working. Shown once; never stored, and never shown again. */
    public record TestTicket(String ticket, Instant expiresAt) {
    }

    // ── Private helpers ────────────────────────────────────────────────────────

    /**
     * Every realm-global Keycloak alias this connection holds is a name a write or a delete can reach on its own, so
     * each is asked separately whether a second Organization also holds it. Which aliases those are is
     * {@link ConnectionRouting#everyAliasOf}'s to say, and only its: the succession recorder reads clause 2's evidence
     * out of the same set and {@code SuccessionService.undo} clears it, so a second spelling here would let the three
     * drift apart.
     */
    private void requireSoleHolderOfEveryAlias(SsoConnectionRecord entity) {

        routing.everyAliasOf(entity).forEach(duplicateAliasGuard::requireSoleHolder);
    }

    /**
     * The proof an updated connection keeps, and the revocation that goes with losing it.
     *
     * <p>
     * A cleared stamp is not only this row's business. Every email domain this connection vouched for was proved by the
     * directory that stamp names and by nothing else, so each of them falls with it - otherwise an administrator proves
     * a domain against their own directory, repoints the connection at somebody else's, and spends the first
     * Organization's ownership on the second. Called from both write paths, because the SAML-draft branch clears the
     * stamp too and a draft is one metadata field away from being brokered.
     *
     * <p>
     * The stamp surviving is the ordinary case and writes nothing: only a stamp that was set and is now gone revokes.
     */
    private Instant provedAtAfterRepointing(SsoConnectionRecord stored, String newAadTenantId,
            SamlTrustRoot newTrustRoot) {

        var provedAt = EntraTenantProof.provedAtAfter(stored, newAadTenantId, newTrustRoot);
        if (stored.getTenantProvedAt() != null && provedAt == null) {
            emailDomainClaims.revokeVouchedBy(stored.getOrganizationId(), stored.getId());
        }
        return provedAt;
    }

    /**
     * What a SAML write records about the descriptor URL its provider publishes metadata at.
     *
     * <p>
     * Written by exactly this one place so the two write paths cannot disagree. The URL is whatever
     * {@link SamlMetadataUrlSource} settled - derived for a Microsoft directory, supplied and guarded otherwise, and
     * null on every OIDC write, which is what makes a connection that stops being SAML stop naming an address it no
     * longer has. The Entra application id lands in {@code providerClientId}; that source already falls back to the
     * stored value, so a write settling nothing leaves the column alone. The OIDC client id shares that column and is
     * written by {@link OidcCredentialSource#recordedOn}, which runs over the result of this method: each protocol
     * writes its own answer, and the later call is the OIDC one so neither can overwrite the other.
     *
     * <p>
     * The three freshness columns follow the URL rather than outliving it. A write that asked records what it learned,
     * {@code false} included: this path did ask, and null on that column means "never asked" rather than "asked and got
     * nothing", which is the distinction {@link SsoConnectionRecord} exists to keep. A write that leaves no URL at all
     * clears all three, because a row saying its metadata was confirmed against an address it no longer holds is the
     * same lie the cleared {@code samlSsoUrl} above exists to stop telling.
     *
     * <p>
     * {@code metadataConfirmedAt} moves only on a success, and on a failure takes whatever confirmation still describes
     * the URL the row will hold - {@link ResolvedSamlMetadata#survivingConfirmation}, which is null across a repoint.
     * So a URL that stops answering ages its own last confirmation rather than erasing it, while a URL the write is
     * moving to starts with none rather than inheriting one it never earned; carrying the column across untouched would
     * have the console report "Confirmation stopped, last confirmed 1 Sep" against an address typed today that has
     * never answered once, which is the lie {@link SsoConnectionStore#stampMetadataCheck} guards one table over with
     * its {@code AND saml_metadata_url = :#{#v.url}}. Nothing here touches a working certificate. The clock is the
     * injected one, never {@code now()} in SQL.
     */
    private SsoConnectionRecord withDescriptor(SsoConnectionRecord entity, ResolvedSamlMetadata descriptor) {

        var described = entity.toBuilder().samlMetadataUrl(descriptor.metadataUrl())
                .providerClientId(descriptor.config().samlApplicationId());
        if (descriptor.metadataUrl() == null) {
            return described.metadataReachable(null).metadataCheckedAt(null).metadataConfirmedAt(null).build();
        }
        var askedAt = clock.instant();
        return described.metadataReachable(descriptor.descriptorAnswered()).metadataCheckedAt(askedAt)
                .metadataConfirmedAt(descriptor.descriptorAnswered() ? askedAt : descriptor.survivingConfirmation())
                .build();
    }

    /**
     * Persists a row that may be claiming an Entra tenant, turning the partial unique index's integrity violation into
     * a domain conflict rather than an opaque 500.
     */
    private SsoConnectionRecord saveClaimingTenant(SsoConnectionRecord entity) {

        try {
            return repository.save(entity);
        } catch (RuntimeException ex) {
            var conflict = entraTenantGuard.tenantConflictOrNull(ex, entity.getAadTenantId());
            if (conflict == null) {
                throw ex;
            }
            throw conflict;
        }
    }

    private SsoConnectionRecord requireOwned(Long id, String organizationId) {

        return repository.findByOrganizationIdAndId(organizationId, id)
                .orElseThrow(() -> new NotFoundException("SSO connection not found: " + id));
    }

    /**
     * Persists the ENABLED-flip save that follows a successful broker call, turning the partial unique index's
     * integrity violation into a domain conflict rather than an opaque 500.
     *
     * <p>
     * Unlike the DRAFT save ({@link #saveClaimingTenant}), the broker connection for {@code alias} has already been
     * created by the time this runs, so a conflict here also best-effort removes it - otherwise the rejected request
     * would leave an orphaned Keycloak IdP behind. What {@link SuccessionService#aliasesSafeToDestroy} will not let it
     * remove, and why, is that method's to explain.
     *
     * <p>
     * <strong>That question is asked before the save, and it has to be.</strong> The exception this catches is a real
     * Postgres 23505 on {@code uq_sso_connection_aad_tenant_id} - {@link EntraTenantGuard#tenantConflictOrNull} matches
     * that index by name, so nothing else reaches the compensation - and both callers are {@code @Transactional}. By
     * the time the catch block runs, the transaction is aborted and Postgres refuses every further statement on it with
     * {@code 25P02}. A read issued there would throw, the best-effort catch below would swallow it, and the identity
     * provider would silently never be removed - on every tenant-conflict path, not only a succession one. Asked
     * beforehand the answer is identical, because nothing inside this transaction can change which connections declare
     * that they succeed this one.
     *
     * <p>
     * It is not asked at all for a connection carrying no Entra tenant, which is most of them.
     * {@link EntraTenantGuard#aliasesAtRiskOfTenantConflict} owns that half - the index is partial on a non-null
     * {@code aad_tenant_id}, so such a row is not in it and cannot violate it - and answers with the aliases rather
     * than a yes or no, which is what keeps this method free of a branch it would otherwise have to state twice.
     *
     * <p>
     * The Organization travels on {@code entity} rather than beside it, so the cleanup cannot be pointed at a different
     * one from the row being saved.
     */
    private SsoConnectionRecord saveEnabledClaimingTenant(SsoConnectionRecord entity, String alias,
            String aadTenantId) {

        var removable = successions.aliasesSafeToDestroy(entity,
                entraTenantGuard.aliasesAtRiskOfTenantConflict(entity.getAadTenantId(), alias));
        try {
            return repository.save(entity);
        } catch (RuntimeException ex) {
            var conflict = entraTenantGuard.tenantConflictOrNull(ex, aadTenantId);
            if (conflict == null) {
                throw ex;
            }
            removeBrokerQuietly(entity.getOrganizationId(), removable);
            throw conflict;
        }
    }

    /**
     * Takes back the identity provider the failed save had just brokered, so a rejected request leaves no orphan.
     *
     * <p>
     * <strong>Except on a connection an open succession names as its predecessor, where it deliberately leaves the
     * orphan standing.</strong> On {@link #update} the alias it is handed already existed before the request began, so
     * this is not undoing a create at all: it is deleting the customer's live identity provider, and with it every
     * {@code federated_identity} row on that alias. Those rows are the evidence a succession matches against, and this
     * is R11's failure exactly - the database rolls back, Keycloak does not, and nothing records what was lost. The
     * domain guard in {@link #update} cannot see this one, because a save that changes no domain still reaches it.
     *
     * <p>
     * Which aliases may be destroyed is {@link SuccessionService#aliasesSafeToDestroy}'s to answer, and it answers with
     * none while a succession names this connection - an empty list being a no-op on the port. Refusing the whole
     * update instead would take a credential rotation away from a customer for the length of their migration, to guard
     * a path that needs an Entra tenant conflict to be reached at all.
     *
     * <p>
     * It takes the answer rather than asking for it, because it runs on an aborted transaction that can carry no
     * further read. {@link #saveEnabledClaimingTenant} says why.
     */
    private void removeBrokerQuietly(String organizationId, List<String> aliases) {

        try {
            identityBrokerAdmin.removeConnection(organizationId, aliases);
        } catch (RuntimeException ignored) {
            // best effort - the tenant conflict is the error that matters; never mask it with a cleanup failure
        }
    }

    /**
     * What the administrator typed on the connection, or none when nothing was. Package-private rather than private so
     * {@link SuccessionService} reprovisions from the same declaration this class does: two readings of one field is
     * how a re-provisioning path comes to retire an alias the other one keeps.
     */
    static List<String> emailDomainsOf(SsoConnectionRecord e) {

        return Objects.requireNonNullElse(e.getEmailDomains(), List.of());
    }

    private SsoConnection toModel(SsoConnectionRecord e) {

        var domains = emailDomainsOf(e);
        var provider = e.getProvider();
        var routes = routing.routesOf(e);
        var routedDomains = routes.stream().map(ConnectionRoute::domain).toList();
        var status = e.getStatus();
        var protocol = e.getProtocol();
        var lastTestOutcome = e.getLastTestOutcome();
        var readiness = ConnectionReadiness.of(status, lastTestOutcome, routedDomains);
        return new SsoConnection(e.getId(), e.getOrganizationId(), protocol, e.getDisplayName(), status, domains,
                e.getKeycloakIdpAlias(), provider, e.getAadTenantId(), e.getHealth(), e.getHealthDetail(),
                e.getHealthCheckedAt(), Objects.requireNonNullElse(e.getGraphConsent(), GraphConsent.UNKNOWN),
                e.getGraphConsentDetail(), e.getGraphConsentCheckedAt(), consentAssembler.consentUrlOf(e),
                e.getTenantProvedAt(), routedDomains, routes, lastTestOutcome,
                ConnectionTestFailure.nameOf(e.getLastTestDetail()), e.getLastTestAt(), readiness,
                e.getIssuerReachable(), e.getIssuerCheckedAt(),
                ConnectionHandover.of(protocol, e.getSamlSsoUrl(), e.getCallbackAcknowledgedAt(), lastTestOutcome),
                e.getSamlMetadataUrl(), e.getMetadataReachable(), e.getMetadataConfirmedAt(), e.getMetadataCheckedAt(),
                e.getProviderClientId(), e.getOidcSecretExpiry(), e.getOidcSecretExpiresAt(), e.getSamlTrustRoot(),
                successions.successionOf(e));
    }
}
