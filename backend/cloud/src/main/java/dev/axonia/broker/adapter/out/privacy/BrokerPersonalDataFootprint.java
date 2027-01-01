package dev.axonia.broker.adapter.out.privacy;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.personaldata.Classification;
import dev.axonia.shared.api.personaldata.ColumnFootprint;
import dev.axonia.shared.api.personaldata.DataCategory;
import dev.axonia.shared.api.personaldata.Disposition;
import dev.axonia.shared.api.personaldata.PersonalDataFootprint;
import dev.axonia.shared.api.personaldata.TableFootprint;

/**
 * The identity broker's tables: federated sign-in connections and their routes, email domain claims, sign-in test
 * tickets, succession links and platform accounts. Most of them hold IdP plumbing - protocol settings, routing, hashed
 * tickets - not people. Two are about a person: {@code sso_succession_link}, which records that one member's account
 * was joined to an arrival, and {@code platform_account}, which records a person on axonia rather than on a tenant.
 *
 * <p>
 * {@code sso_connection.graph_consent}, {@code graph_consent_detail} and {@code graph_consent_checked_at} record
 * whether axonia's own Graph app holds admin consent in the tenant's directory, and when that was last checked. The
 * detail column can carry a raw Microsoft error body, but it describes the state of the app registration, not a member,
 * so it is not personal data - it sits beside {@code health_detail}, which already carries the same kind of diagnostic
 * text for the same reason.
 *
 * <p>
 * {@code sso_connection.tenant_proved_at} is the one column on that table derived from a member's own sign-in, and it
 * is still not personal data: it records that <em>somebody</em> Microsoft authenticated at the connection's directory
 * reached axonia through it, and never who. Nothing about it identifies, singles out or is attributable to a person - a
 * directory of one is not what an Entra tenant is - and erasing a member must not un-prove the Organization's
 * directory, so {@code notPersonal} is both the accurate classification and the safe one.
 */
@Component
public class BrokerPersonalDataFootprint implements PersonalDataFootprint {

    static final String PLATFORM_ACCOUNT = "platform_account";

    static final String SUCCESSION_LINK = "sso_succession_link";

    /** The person column of {@code platform_account}, and what both its export and its erasure match on. */
    static final String SUBJECT = "subject";

    @Override
    public List<TableFootprint> tables() {

        return List.of(ssoConnection(), ssoConnectionDomain(), ssoEmailDomainClaim(), emailDomainSettlement(),
                ssoConnectionTestTicket(), ssoSuccessionLink(), platformAccount(), platformAccountBackfill(),
                identityOrganizationRemoval());
    }

    /**
     * A person on axonia rather than on a tenant (V109), so the one table here with no {@code organization_id}:
     * {@code subject} is the person, and {@code email} and {@code display_name} are the latest values they signed in
     * with. Everything on the row describes that one person, so all three are {@code DELETE_ROW}, and erasing the
     * person takes it through {@link BrokerPersonDataEraser} rather than through any Organization's purge.
     * {@code first_seen_at} and {@code last_seen_at} say when axonia saw them and travel with their export.
     */
    private TableFootprint platformAccount() {

        return TableFootprint.builder().table(PLATFORM_ACCOUNT).category(DataCategory.WHO_YOU_ARE)
                .personal(List.of(new ColumnFootprint(SUBJECT, Classification.SUBJECT, Disposition.DELETE_ROW),
                        new ColumnFootprint("email", Classification.PERSONAL_CONTENT, Disposition.DELETE_ROW),
                        new ColumnFootprint("display_name", Classification.PERSONAL_CONTENT, Disposition.DELETE_ROW)))
                .notPersonal(Set.of("first_seen_at", "last_seen_at"))
                .exportedContext(Set.of("first_seen_at", "last_seen_at")).build();
    }

    /**
     * The one row leasing and completing the Keycloak backfill of {@code platform_account} (V110, V111): nobody's data.
     */
    private TableFootprint platformAccountBackfill() {

        return TableFootprint.builder().table("platform_account_backfill").category(DataCategory.WHO_YOU_ARE)
                .personal(List.of()).notPersonal(Set.of("id", "started_at", "completed_at")).build();
    }

    /**
     * {@code last_test_outcome}, {@code last_test_detail} and {@code last_test_at} record what the last brokered
     * sign-in test through the connection said, and they sit beside {@code health_detail} for the same reason: the
     * verdict describes whether the connection can sign anybody in, not who signed in through it.
     *
     * <p>
     * That is a constraint on what may be written there as much as a classification of what is. <strong>
     * {@code last_test_detail} takes a bounded reason code, never free text from an identity provider.</strong> The
     * hazard is concrete rather than theoretical: the natural implementation is "store the Keycloak error from the
     * failed sign-in", and this feature's headline error is <em>"You are already authenticated as different user
     * 'alice' in this session"</em> - a username, quoted verbatim. Storing that, or the verified token's {@code sub},
     * or an address, would make this table personal data and this declaration false, and nothing would catch it:
     * {@code PersonalDataFootprintTest} reads {@code information_schema}, so it can see that a column exists and never
     * what a customer's row put in it.
     *
     * <p>
     * {@code oidc_issuer} and {@code saml_sso_url} are the only provider configuration this table holds, and both are
     * addresses rather than people: the URL a customer's own users are redirected to, and the URL their browser POSTs
     * an assertion to. The raw SAML metadata document those were parsed out of is deliberately <em>not</em> stored, and
     * that is what keeps this declaration true rather than merely convenient - a SAML descriptor may carry a
     * {@code ContactPerson} element naming a real technical contact and their address, so storing the document would
     * have made this table personal data with nothing in the suite to notice.
     *
     * <p>
     * {@code issuer_reachable}, {@code issuer_checked_at} and {@code callback_acknowledged_at} record what axonia found
     * when it looked for the connection's provider, and that an administrator said they had registered our callback
     * URL. The last of those is stamped because a person acted, but it names no person and is attributable to none - it
     * sits beside {@code tenant_proved_at}, which records that <em>somebody</em> signed in and never who.
     *
     * <p>
     * {@code saml_metadata_url} is where a directory publishes its metadata document, an address rather than a person -
     * the document itself is never stored, for the same reason the raw SAML metadata behind {@code saml_sso_url} is
     * not. {@code metadata_reachable}, {@code metadata_checked_at} and {@code metadata_confirmed_at} record what axonia
     * found when it looked at that address and when, exactly as {@code issuer_reachable} does for the OIDC issuer.
     * {@code provider_client_id} is the public identifier of axonia's own registration at the provider, and it is one
     * column serving two protocols: on OIDC the client id that rides in every authorization URL, and on Entra over SAML
     * the same app registration's application id, which is half of the metadata address axonia derives. Either way it
     * names a registration on the provider's own console and never a person. None of these five names, singles out or
     * describes a person.
     *
     * <p>
     * {@code oidc_secret_expiry} and {@code oidc_secret_expires_at} record what an administrator stated about when this
     * connection's OIDC client secret stops working, and when - a fact about a credential, not about a person. Nobody
     * is named, singled out or described by a state name or an expiry date; both sit beside
     * {@code callback_acknowledged_at} as an administrator's assertion about the connection rather than about
     * themselves.
     *
     * <p>
     * {@code expiry_warned_threshold_days} records which expiry warning has already gone out for the credential
     * currently on this row - a fact about the connection's own notification state, not about a person. It names
     * nobody, and unlike {@code tenant_proved_at} it is not derived from any member's activity: nothing about who
     * signed in or when feeds it. It is cleared whenever the credential is replaced, so it never outlives the secret it
     * describes.
     *
     * <p>
     * {@code saml_trust_root} records which keys the identity provider validates this connection's assertions against,
     * the descriptor address axonia derived or a certificate the administrator pasted - a fact about the connection's
     * configuration, written by the save that handed it over. It names nobody and, like
     * {@code expiry_warned_threshold_days}, is derived from no member's activity.
     *
     * <p>
     * {@code succeeds_connection_id}, {@code succession_closes_at} and {@code succession_closed_at} record which
     * connection this one succeeds and when that declaration's relaxation window shuts - a fact about the customer's
     * migration between two of their own connections, not about anybody who signs in through either.
     * {@code succession_matched_total} is how many that migration amounted to once the rows naming those people have
     * been deleted: a count on the same plumbing, singling nobody out.
     */
    private TableFootprint ssoConnection() {

        return TableFootprint.builder().table("sso_connection").category(DataCategory.ACCESS_AND_SECURITY)
                .personal(List.of())
                .notPersonal(Set.of("id", "organization_id", "protocol", "display_name", "status", "email_domains",
                        "keycloak_idp_alias", "created_at", "updated_at", "version", "health", "health_detail",
                        "health_checked_at", "provider", "aad_tenant_id", "graph_consent", "graph_consent_detail",
                        "graph_consent_checked_at", "tenant_proved_at", "last_test_outcome", "last_test_detail",
                        "last_test_at", "oidc_issuer", "saml_sso_url", "issuer_reachable", "issuer_checked_at",
                        "callback_acknowledged_at", "saml_metadata_url", "metadata_reachable", "metadata_checked_at",
                        "metadata_confirmed_at", "provider_client_id", "oidc_secret_expiry", "oidc_secret_expires_at",
                        "expiry_warned_threshold_days", "saml_trust_root", "succeeds_connection_id",
                        "succession_closes_at", "succession_closed_at", "succession_matched_total"))
                .build();
    }

    /**
     * Which identity provider serves which of the tenant's email domains. Every column is IdP plumbing: the company's
     * own DNS name, the Keycloak alias routing it, and the connection it belongs to. No member's address is stored here
     * - an address is matched against the domain at login time, inside Keycloak - so nothing on the row identifies,
     * singles out or describes a person. It sits beside {@code sso_connection}, whose routing it took over, for exactly
     * that reason. {@code succeeded_domain} is another of the tenant's own domains, not a member's address, so it is
     * plumbing on the same footing as {@code domain} itself.
     *
     * <p>
     * {@code last_test_outcome}, {@code last_test_detail} and {@code last_test_at} record what the last brokered
     * sign-in test through this route's own alias said, mirroring the three columns of the same name on
     * {@code sso_connection}, and they carry the same constraint: {@code last_test_detail} takes a bounded
     * {@code ConnectionTestFailure} name, never an identity provider's own words, which name people. The verdict
     * describes whether the route can sign anybody in, not who signed in through it.
     */
    private TableFootprint ssoConnectionDomain() {

        return TableFootprint.builder().table("sso_connection_domain").category(DataCategory.ACCESS_AND_SECURITY)
                .personal(List.of())
                .notPersonal(Set.of("id", "sso_connection_id", "organization_id", "domain", "keycloak_idp_alias",
                        "created_at", "updated_at", "version", "last_test_outcome", "last_test_detail", "last_test_at",
                        "succeeded_domain"))
                .build();
    }

    /**
     * A tenant's claim on an email namespace, not a fact about anybody in it. {@code domain} is the company's own DNS
     * name and {@code token} is a random string the company publishes in that zone, so nothing on the row identifies or
     * describes a person - no member's address is stored here, and an address is only ever matched against the domain
     * at login time, inside Keycloak. It sits beside {@code sso_connection} for the same reason: IdP plumbing.
     * {@code proof_method} names how that ownership was proved (a DNS record, or a Microsoft directory), which
     * describes the claim, not a member. {@code vouched_by_connection_id} points at the {@code sso_connection} that
     * vouched for a Microsoft proof, and that table is itself IdP plumbing rather than personal data, so a foreign key
     * into it carries no more about a person than the id it references does.
     */
    private TableFootprint ssoEmailDomainClaim() {

        return TableFootprint.builder().table("sso_email_domain_claim").category(DataCategory.ACCESS_AND_SECURITY)
                .personal(List.of()).notPersonal(Set.of("id", "organization_id", "domain", "token", "verified_at",
                        "proof_method", "vouched_by_connection_id", "created_at", "updated_at", "version"))
                .build();
    }

    /** Work still to be done at the identity provider about a company's own domains, which says nothing of a person. */
    private TableFootprint emailDomainSettlement() {

        return TableFootprint.builder().table("email_domain_settlement").category(DataCategory.ACCESS_AND_SECURITY)
                .personal(List.of()).notPersonal(Set.of("id", "organization_id", "domain", "provider_alias", "due_at"))
                .build();
    }

    /**
     * One authorisation to record one sign-in test's verdict, and nothing else. The row names an Organization, a
     * connection, the digest of an opaque secret and the two instants that bound its life; it never names, and cannot
     * be used to find, the person who was handed the link or the person who spent it. That is not an accident of the
     * schema but the point of the credential: it carries no identity, which is exactly what makes it safe to hand to
     * somebody in the customer's directory who holds no axonia standing.
     *
     * <p>
     * {@code token_hash} is a credential digest rather than a person's data, on the same footing as
     * {@code scim_token.token_hash} - and unlike {@code personal_access_token.token_hash}, there is no member to whom
     * it could be attributed even in principle, because a ticket is bound to a connection rather than to a holder.
     *
     * <p>
     * {@code keycloak_idp_alias} is the route the ticket authorises a verdict about, an identity-provider name of the
     * Organization's own and plumbing exactly as {@code sso_connection_domain.keycloak_idp_alias} is.
     */
    private TableFootprint ssoConnectionTestTicket() {

        return TableFootprint.builder().table("sso_connection_test_ticket").category(DataCategory.ACCESS_AND_SECURITY)
                .personal(List.of())
                .notPersonal(Set.of("id", "organization_id", "sso_connection_id", "keycloak_idp_alias", "token_hash",
                        "expires_at", "redeemed_at", "created_at", "updated_at", "version"))
                .build();
    }

    /**
     * Unlike the two tables above it, this one is about a person. {@code user_id} is a member's subject and
     * {@code matched_address} is an address they held, so the row is squarely personal data: it says that this named
     * person's account was joined to an arrival, on this address, on this day.
     *
     * <p>
     * {@code DELETE_ROW}, because the row exists only to describe that one person's match. Erasing the member takes it,
     * and what remains is the succession itself, which is the customer's declaration rather than anybody's data.
     *
     * <p>
     * The export carries what the match said, not which rows it was written on: {@code sso_connection_id} gives way to
     * {@code connection}, the connection's own display name, and {@code id}, {@code organization_id} and
     * {@code version} stay behind as this database's bookkeeping.
     */
    private TableFootprint ssoSuccessionLink() {

        return TableFootprint.builder().table(SUCCESSION_LINK).category(DataCategory.ACCESS_AND_SECURITY)
                .personal(List.of(new ColumnFootprint("user_id", Classification.SUBJECT, Disposition.DELETE_ROW),
                        new ColumnFootprint("matched_address", Classification.PERSONAL_CONTENT,
                                Disposition.DELETE_ROW)))
                .notPersonal(Set.of("id", "organization_id", "sso_connection_id", "matched_by", "linked_at",
                        "created_at", "updated_at", "version"))
                .exportedContext(Set.of("matched_by", "linked_at", "created_at", "updated_at"))
                .exportedLabels(Set.of("connection")).build();
    }

    /** Which Organizations still have to go at the identity provider, by id alone. */
    private TableFootprint identityOrganizationRemoval() {

        return TableFootprint.builder().table("identity_organization_removal")
                .category(DataCategory.ACCESS_AND_SECURITY).personal(List.of())
                .notPersonal(Set.of("organization_id", "due_at", "begun_at")).build();
    }
}
