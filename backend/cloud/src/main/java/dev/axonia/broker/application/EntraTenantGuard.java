package dev.axonia.broker.application;

import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.broker.domain.EntraTenantBinding;
import dev.axonia.broker.domain.OidcIssuerSource;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ValidationException;
import lombok.Builder;

/**
 * Guards the one field on an SSO connection that is a capability rather than a description.
 *
 * <p>
 * axonia's Azure app registration is multi-tenant and every customer grants it admin consent, so the Graph client
 * credential identifies axonia, not a customer. {@code aadTenantId} is therefore what decides which directory every
 * Microsoft Graph call reads. Left unconstrained, an administrator holding {@code sso:write} in one Organization could
 * name another customer's tenant, a public value, and have that customer's group list rendered in their own
 * role-binding UI. Row-level security cannot catch it: the row legitimately belongs to the caller and only the value
 * names somebody else.
 *
 * <p>
 * Two constraints narrow it. The tenant must equal the first path segment of the connection's login target, and that
 * login target must sit on a Microsoft identity host - see {@link EntraTenantBinding}, which does the host check. The
 * host allowlist is what makes the pairing mean anything at all, which is why it is applied at create time and
 * re-applied on every update of an ENTRA row. Separately, a partial unique index makes the claim exclusive across
 * Organizations, whose violation is translated here into a domain conflict rather than an opaque 500.
 *
 * <p>
 * <strong>None of that shows the Organization owns the directory.</strong> The tenant and the login target arrive in
 * the same request body from the same administrator, so agreeing with each other establishes self-consistency and
 * nothing more, and this class touches no state that could say otherwise. What decides whether Microsoft Graph is ever
 * read is {@link EntraTenantProof}, which waits for a brokered sign-in that Microsoft issued for that very directory.
 * Everything here is a precondition for that proof, never a substitute for it.
 *
 * <p>
 * <strong>The host pin is load-bearing for that proof, so do not relax it.</strong> "Narrow" above describes what these
 * checks achieve on their own; it is not an invitation to loosen them. {@link EntraTenantProof} compares the
 * {@code tid} on a sign-in token against {@code aadTenantId}, and that comparison is worth something only because the
 * issuer pinned here is Microsoft's: Keycloak discovers the OIDC signing keys from the issuer, so pinning the issuer to
 * {@code login.microsoftonline.com} or {@code sts.windows.net} is what makes the {@code tid} Microsoft's word rather
 * than the administrator's. Accept an arbitrary issuer and an administrator points it at an OpenID provider they run,
 * which emits whatever {@code tid} they ask for, and the proof downstream confirms them against themselves. Widening
 * {@link EntraTenantBinding}'s host set - to a sovereign cloud, say - therefore has to reckon with tenant ownership,
 * not only with which Graph base URL the tokens would be minted against.
 */
@Component
public class EntraTenantGuard {

    private static final String TENANT_UNIQUE_INDEX = "uq_sso_connection_aad_tenant_id";

    private final SamlMetadataParser samlMetadataParser = new SamlMetadataParser();

    /**
     * The tenant a newly created row may keep, validated against the login target the same body carries.
     *
     * <p>
     * A non-ENTRA body naming a tenant is rejected rather than ignored. Only the ENTRA path runs the binding check, so
     * a tenant carried by any other provider would reach the column having passed no Microsoft-host allowlist at all,
     * and would take that tenant's slot in an index that is unique across Organizations - permanently locking out the
     * customer who actually owns the directory. Rejecting says so to the API client; silently dropping the value would
     * not. A blank tenant claims no directory and is simply normalised away, mirroring
     * {@link #validatedTenantForUpdate}, which clears the column whenever a row stops being ENTRA.
     */
    public String validatedTenantForCreate(IdpProvider provider, String aadTenantId, SsoProtocol protocol,
            SsoProviderConfig config) {

        if (!provider.federatesMicrosoftDirectory()) {
            if (aadTenantId != null && !aadTenantId.isBlank()) {
                throw new ValidationException("SSO_CONFIG_MISMATCH",
                        "aadTenantId is only accepted on an ENTRA connection, and this one declares provider "
                                + provider
                                + ". Send provider ENTRA to federate a Microsoft tenant, or omit aadTenantId.");
            }
            return null;
        }
        requireTenantPairing(aadTenantId, protocol, config);
        return aadTenantId;
    }

    private void requireTenantPairing(String aadTenantId, SsoProtocol protocol, SsoProviderConfig config) {

        if (aadTenantId == null || aadTenantId.isBlank()) {
            throw new ValidationException("SSO_CONFIG_MISMATCH",
                    "An Entra connection requires a non-blank aadTenantId - it identifies the customer tenant that "
                            + "Microsoft Graph calls target");
        }
        requireBinding(aadTenantId, protocol, config);
    }

    /**
     * The tenant an updated row may keep, validated against the login target the same body carries.
     *
     * <p>
     * Every update of an ENTRA row is checked, not only one that restates {@code provider} or {@code aadTenantId}. A
     * body carrying neither still rewrites the login target, so without this the row drifts to "tenant T, issuer
     * anything" and the create-time binding stops meaning anything for the rest of the connection's life.
     *
     * <p>
     * Leaving ENTRA returns {@code null}: a row that no longer federates the tenant must stop naming it, because the
     * column holds a slot in a unique index that is global across Organizations and a stale value would block the
     * tenant's rightful owner from ever onboarding.
     *
     * <p>
     * A body that restates neither field and finds a blank stored tenant is allowed through rather than rejected. It
     * claims no directory and mints no Graph token, and the V9 backfill can produce {@code provider=ENTRA} with no
     * tenant, whose owner must still be able to edit the connection to repair it. On OIDC that repair now has to name
     * the tenant, because {@link OidcIssuerSource} derives the sign-in address from it and refuses to take one from the
     * request; this method is not what refuses such a body, and still would not.
     */
    public String validatedTenantForUpdate(TenantUpdate update) {

        if (!update.provider().federatesMicrosoftDirectory()) {
            return null;
        }
        var effective = effectiveTenantId(update.requestedTenantId(), update.storedTenantId());
        if (update.restatesTheTenantPairing()) {
            requireTenantPairing(effective, update.protocol(), update.config());
        } else if (effective != null && !effective.isBlank()) {
            requireBinding(effective, update.protocol(), update.config());
        }
        return effective;
    }

    /**
     * The tenant an update actually operates on: what the body asks for, or what the row already holds when the body
     * asks for nothing. Absent means "leave unchanged", never "clear", which is why null falls back rather than wins.
     *
     * <p>
     * Public because the caller has to derive the Entra issuer from this same value before handing the config to
     * {@link #validatedTenantForUpdate}, and a second statement of the rule there is exactly how a row would come to
     * carry one tenant's id and another tenant's sign-in address.
     */
    public static String effectiveTenantId(String requestedTenantId, String storedTenantId) {

        return requestedTenantId != null ? requestedTenantId : storedTenantId;
    }

    /**
     * The inputs deciding what an update does to {@code aad_tenant_id}: what it asks for, and what is already there.
     */
    @Builder
    public record TenantUpdate(IdpProvider provider, IdpProvider requestedProvider, String requestedTenantId,
            String storedTenantId, SsoProtocol protocol, SsoProviderConfig config) {

        boolean restatesTheTenantPairing() {

            return requestedProvider != null || requestedTenantId != null;
        }
    }

    private void requireBinding(String aadTenantId, SsoProtocol protocol, SsoProviderConfig config) {

        var loginTargets = loginTargets(protocol, config);
        if (loginTargets.stream().noneMatch(url -> EntraTenantBinding.binds(aadTenantId, url))) {
            throw new ValidationException("SSO_CONFIG_MISMATCH", "aadTenantId '" + aadTenantId
                    + "' does not name the tenant the connection logs in through (" + String.join(", ", loginTargets)
                    + "). Both must identify the same customer tenant, and the login target must be a Microsoft "
                    + "identity endpoint (login.microsoftonline.com or sts.windows.net) in the commercial cloud.");
        }
    }

    /**
     * The tenant a DRAFT keeps: the trimmed value for an ENTRA draft, or null.
     *
     * <p>
     * Deliberately unvalidated, unlike everything else here. A draft is excluded from the tenant unique index and is
     * never brokered, so the value stays raw until the draft is activated and one of the {@code validatedTenant*}
     * methods above puts it against the connection's login target.
     */
    public String draftTenant(IdpProvider provider, String aadTenantId) {

        if (!provider.federatesMicrosoftDirectory() || aadTenantId == null || aadTenantId.isBlank()) {
            return null;
        }
        return aadTenantId.trim();
    }

    /**
     * The aliases a save's tenant-conflict compensation could ever be asked to take back: {@code alias} for a
     * connection claiming an Entra tenant, and none at all for one that claims none.
     *
     * <p>
     * {@code uq_sso_connection_aad_tenant_id} is partial - {@code WHERE aad_tenant_id IS NOT NULL AND status <>
     * 'DRAFT'} - so a row carrying no tenant is not in the index and cannot violate it, and
     * {@link #tenantConflictOrNull} matches that index and nothing else. The compensation therefore cannot fire for
     * such a row, and everything the caller would have prepared for it is work nobody will use: an indexed read on
     * every save, and a warning logged on a request that succeeds.
     *
     * <p>
     * It answers with a list rather than a yes or no so the caller stays one expression. That is not only taste:
     * {@code SsoConnectionService} sits on PMD's class-level cyclomatic ceiling, and a branch there is a build failure
     * rather than a style choice.
     */
    public List<String> aliasesAtRiskOfTenantConflict(String aadTenantId, String alias) {

        return aadTenantId == null ? List.of() : List.of(alias);
    }

    /**
     * Returns the domain conflict when {@code thrown} is the tenant-uniqueness violation, and {@code null} when it is
     * anything else, so the caller can rethrow an unrelated failure untouched.
     */
    public ConflictException tenantConflictOrNull(Throwable thrown, String aadTenantId) {

        for (var cause = thrown; cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null && cause.getMessage().contains(TENANT_UNIQUE_INDEX)) {
                return new ConflictException("SSO_TENANT_ALREADY_CLAIMED", "Entra tenant " + aadTenantId
                        + " is already connected by another SSO connection. A tenant identifies exactly one customer "
                        + "directory, so it can back only one connection.");
            }
        }
        return null;
    }

    /**
     * The URLs that name the tenant Keycloak brokers logins to. OIDC carries it in the issuer. SAML has no issuer, but
     * Entra's published metadata names the tenant in both the entity id ({@code https://sts.windows.net/{tenant}/}) and
     * the single sign-on URL ({@code https://login.microsoftonline.com/{tenant}/saml2}), so SAML is bound to those
     * rather than left unchecked.
     */
    private List<String> loginTargets(SsoProtocol protocol, SsoProviderConfig config) {

        return switch (protocol) {
            case OIDC -> List.of(String.valueOf(config.oidc().issuer()));
            case SAML -> {
                var m = samlMetadataParser.parse(config.samlMetadataXml());
                yield List.of(String.valueOf(m.entityId()), String.valueOf(m.ssoUrl()));
            }
        };
    }
}
