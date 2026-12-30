package dev.axonia.broker.application;

import java.time.Instant;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import dev.axonia.broker.application.port.out.SamlMetadataDocuments;
import dev.axonia.broker.domain.EntraFederationMetadataUrl;
import dev.axonia.broker.domain.LiveConnectionGuard;
import dev.axonia.broker.domain.OidcCredentialSource;
import dev.axonia.broker.domain.OidcIssuerSource;
import dev.axonia.broker.domain.PublicHttpsUrl;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.broker.domain.SsoProviderConfig;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.shared.api.http.PublicAddresses;
import lombok.Builder;
import lombok.RequiredArgsConstructor;

/**
 * Who decides where a SAML connection's federation metadata is published, and what that answer costs at write time.
 *
 * <p>
 * The counterpart of {@link OidcIssuerSource}, one protocol over, with the same two-sided rule. A vendor that federates
 * a Microsoft directory has exactly one metadata address per application registration, so axonia builds it from
 * {@code aadTenantId} and the application id ({@link EntraFederationMetadataUrl}) and <strong>refuses</strong> to
 * accept one from the request rather than overwriting it, exactly as {@link OidcIssuerSource#resolvedInto} refuses a
 * supplied issuer: silently replacing a value the caller sent would let an administrator believe they had pointed the
 * connection somewhere they had not. The same refusal runs the other way for the same reason, in
 * {@link #refuseSuppliedApplicationId}: an application id has no meaning on a vendor that publishes its own URL. Every
 * other vendor supplies its own address, and a supplied one is shape-checked before it is stored.
 *
 * <p>
 * That check is the control this class exists for. Keycloak, not axonia, dereferences a stored descriptor URL, and it
 * does so from inside the private network where {@link PublicAddresses} never sees the request and
 * {@code OutboundFetchGuard} is not in the path at all. {@link PublicHttpsUrl} is therefore the only guard a supplied
 * URL ever gets, and it is the same code an OIDC issuer goes through rather than a second statement of the same three
 * rules.
 *
 * <p>
 * axonia still fetches the descriptor itself on the way through, because Keycloak takes only certificates from that
 * URL: {@code idpEntityId} and {@code singleSignOnServiceUrl} still have to be written, and they come from parsing a
 * document. The fetched document is put back into {@code samlMetadataXml}, so
 * {@link SsoProviderConfigMapper#toBrokerConfig} keeps one SAML branch however the connection came by its metadata.
 *
 * <p>
 * <strong>A fetch that answers nothing never fails the write.</strong> Where no usable document is available from
 * anywhere else either, the URL is stored and the connection is saved as a DRAFT, which is the choice made here over
 * the two alternatives: it has no {@code idpEntityId} and no {@code singleSignOnServiceUrl}, so it cannot be brokered,
 * and inventing either would put a value into Keycloak that no provider ever published. Throwing instead would fail a
 * configuration write because somebody else's server was down, which is the rule V89 already states for
 * {@code issuer_reachable}. A DRAFT keeps the URL and keeps the connection editable, and the write records
 * {@code metadata_reachable = false} rather than leaving it null: it did ask, and null on that column means never
 * asked.
 *
 * <p>
 * <strong>There is one write that does fail, and it is not this class's decision.</strong> Where the row being updated
 * is already ENABLED, saving it as a DRAFT would take a connection that is signing people in and leave it with nothing
 * to broker from and nothing to be repaired from, so {@link LiveConnectionGuard#requireSomethingToBrokerFrom} refuses
 * that write outright. It is a rule about the connection's stored status rather than about the fetch, so nothing above
 * changes: this class answers the same way whatever the address did, a write carrying a pasted document is accepted
 * whatever the address did, and a customer's endpoint being down still never fails a write on its own.
 *
 * <p>
 * {@link #resolvedInto} must run before {@link SsoProviderConfigMapper#isSamlDraft} is asked, because whether a
 * descriptor URL answered is exactly what decides that question.
 */
@Component
@RequiredArgsConstructor
public class SamlMetadataUrlSource {

    private static final String INVALID = "SSO_METADATA_URL_INVALID";

    private final SamlMetadataDocuments metadataSource;

    /**
     * What a write knows about its descriptor URL once this class has settled it.
     *
     * @param config
     *            what the rest of the write is mapped from. Its {@code samlMetadataUrl} is set <strong>only when this
     *            URL has been confirmed at least once</strong> - by this write's own fetch, or by a stored
     *            {@code metadata_confirmed_at} recorded against this same URL - because that field is what makes
     *            {@link SsoProviderConfigMapper#toBrokerConfig} tell Keycloak to fetch the address itself and drop the
     *            static certificate. See {@link #confirmedBefore} for why "at least once" rather than "just now" is the
     *            right predicate. axonia must never point Keycloak at somewhere axonia has <em>never</em> reached: that
     *            would discard the working certificates the connection holds in exchange for an address nothing has
     *            ever dereferenced, and the connection would verify healthy while signing nobody in.
     * @param metadataUrl
     *            the URL to record on the row, present whether or not it answered, so a sweep can ask it again and an
     *            administrator can see what is configured.
     * @param descriptorAnswered
     *            what asking it found. Meaningful only where {@code metadataUrl} is non-null, which is exactly when a
     *            fetch was attempted.
     * @param survivingConfirmation
     *            the stored {@code metadata_confirmed_at} that still describes {@code metadataUrl}, or null where none
     *            does - because the write is repointing the connection somewhere else, or because nothing was ever
     *            confirmed. The caller writes this on a fetch that failed instead of carrying the column across
     *            untouched: a confirmation is a fact about one URL, and one carried over a repoint has the console
     *            reporting a stop against an address that never once answered. Settled here rather than at the caller
     *            so that one class decides what the confirmation means and the same answer drives both the column and
     *            {@link #confirmedBefore}.
     */
    public record ResolvedSamlMetadata(SsoProviderConfig config, String metadataUrl, boolean descriptorAnswered,
            Instant survivingConfirmation) {
    }

    /**
     * The inputs deciding where a connection's metadata is: what the body says, and what the row already holds.
     *
     * <p>
     * {@code aadTenantId} is the effective one - what the body asks for, or the stored value when it asks for nothing -
     * so the derived URL follows a repoint in the same write that clears {@code tenantProvedAt}.
     * {@code storedApplicationId} plays the same part for the application id, and {@code storedMetadataUrl} for a
     * generic connection's supplied URL, so an update that restates neither keeps the URL it had rather than losing it.
     *
     * <p>
     * <strong>There is no way to express a deliberate clear.</strong> {@link SsoProviderConfig} carries no sentinel
     * distinguishing "leave the URL alone" from "take the URL away": both arrive as an absent field, and a blank string
     * is read as absent by {@code StringUtils.hasText} everywhere else in this class. Inventing one - a blank string
     * meaning "clear", say - would make a field that is absent on every console body suddenly destructive on the day
     * some client sent {@code ""}. A generic connection therefore loses its descriptor URL only by ceasing to be a
     * connection that can have one, which is what the OIDC branch of {@link #resolvedInto} does. Withdrawing one from a
     * SAML connection is a capability a later slice can add explicitly, with a field that says so.
     *
     * <p>
     * {@code storedMetadataUrl} is not re-shape-checked: it passed {@link PublicHttpsUrl#require} on the write that
     * stored it, and re-refusing a value already on the row would fail an unrelated edit over a rule that has already
     * been applied.
     *
     * @param storedMetadataConfirmedAt
     *            the row's {@code metadata_confirmed_at}, which is what tells this class the stored URL has answered at
     *            least once. Read only against {@code storedMetadataUrl}: a confirmation belongs to the address it was
     *            recorded for and means nothing about any other.
     */
    @Builder
    public record SamlMetadataRequest(IdpProvider provider, SsoProtocol protocol, String aadTenantId,
            String storedApplicationId, String storedMetadataUrl, Instant storedMetadataConfirmedAt,
            SsoProviderConfig config) {
    }

    /**
     * The config the rest of the write is handed, with the descriptor URL settled by the provider and, where one
     * answered, the document it published.
     *
     * <p>
     * A URL that is present is always dereferenced, <strong>including when a document was also pasted</strong>.
     * Short-circuiting on the paste is what would let axonia hand Keycloak an address it had never contacted while
     * throwing away the certificates it had just been given. That is not an exotic combination: an Entra SAML write
     * must carry a parseable document, because {@link EntraTenantGuard} binds the tenant against it, and its URL is
     * derived the moment an application id exists - so paste plus URL is the ordinary shape of every Entra SAML
     * connection. One that works today would have broken silently, with no way to withdraw a URL nobody typed.
     *
     * <p>
     * The document a URL served wins over the paste, <strong>but only when it parses</strong>, because it is the
     * document Keycloak itself will read: taking {@code idpEntityId} and {@code singleSignOnServiceUrl} from a paste
     * while telling Keycloak to validate against whatever the URL serves is how the two come to disagree. A URL that
     * answered nothing falls back to the paste for those two fields. Whether it is also kept off the broker config
     * depends on whether it has ever answered at all - see {@link #confirmedBefore}. One that never has is kept off it
     * entirely, so the connection goes on working from the certificates it holds; one that has answered before stays on
     * it, so a save made during a transient outage does not silently end the rotation it was already doing.
     *
     * <p>
     * {@link SamlMetadataDocuments#fetchUsableDocument} is what makes the parse part of the question rather than
     * something a later step discovers. A 200 carrying an HTML error page would otherwise be handed downstream and
     * throw where it is parsed, failing every save of a working connection - a rename included - on the strength of
     * somebody else's proxy. It also gives {@code descriptorAnswered}, and therefore {@code metadata_reachable}, the
     * meaning the rest of this slice reads it with: <em>served usable metadata</em>, not <em>returned 200</em>.
     */
    public ResolvedSamlMetadata resolvedInto(SamlMetadataRequest request) {

        var config = request.config();
        if (request.protocol() != SsoProtocol.SAML) {
            return new ResolvedSamlMetadata(
                    withDescriptor(config, null, request.storedApplicationId(), config.samlMetadataXml()), null, false,
                    null);
        }
        var applicationId = request.provider().federatesMicrosoftDirectory()
                ? applicationIdOf(request)
                : request.storedApplicationId();
        var url = urlFor(request, applicationId);
        if (url == null) {
            return new ResolvedSamlMetadata(withDescriptor(config, null, applicationId, config.samlMetadataXml()), null,
                    false, null);
        }
        var document = metadataSource.fetchUsableDocument(url);
        var confirmedBefore = confirmedBefore(request, url);
        var brokered = document.isPresent() || confirmedBefore != null;
        return new ResolvedSamlMetadata(
                withDescriptor(config, brokered ? url : null, applicationId, document.orElse(config.samlMetadataXml())),
                url, document.isPresent(), confirmedBefore);
    }

    /**
     * When this exact URL last served usable metadata, or null if it never has - which is the predicate that decides
     * whether Keycloak goes on fetching its own certificates from it, and is also the confirmation the row should keep
     * when today's fetch fails.
     *
     * <p>
     * <strong>"Confirmed at least once", not "answered just now", and the difference is a permanent outage.</strong>
     * {@code IdentityBrokerAdmin#upsertConnection} sends a full configuration map that Keycloak replaces wholesale, so
     * a save that omits {@code metadataDescriptorUrl} and {@code useMetadataDescriptorUrl} does not leave them alone,
     * it removes them. Were the answer here "this fetch answered", an ordinary save made while the customer's metadata
     * endpoint happened to be down for ten minutes - a rename, a domain added - would silently downgrade a rotating
     * connection to the static certificate the body pasted, and nothing would ever put it back: the next day's sweep
     * confirms the URL, the console goes green, and {@code SamlBrokerConfigAssertions} reports healthy because a
     * {@code signingCertificate} is present. The connection then breaks on the customer's next certificate roll, which
     * is the exact failure this whole slice exists to prevent, with every readout asserting the opposite.
     *
     * <p>
     * This does not weaken the rule that axonia never points Keycloak at a URL axonia could not reach. That rule is
     * about a URL axonia has <em>never</em> reached, and it still holds: a URL with no stored confirmation falls back
     * to the pasted certificates exactly as before. This one has been reached and parsed, by this deployment, and the
     * row records when.
     *
     * <p>
     * The stored confirmation is read only against the stored URL. A repoint to a different address arrives here with
     * no confirmation of its own, so it has to earn one by answering, and the one the old address earned is dropped
     * rather than carried onto it.
     *
     * <p>
     * <strong>There is one connection shape that cannot earn a first confirmation on its own, and it is this rule
     * meeting {@link SsoWatchUnit}'s ENABLED filter.</strong> A SAML connection resting on a descriptor URL with no
     * pasted document has nothing to broker from when a save's fetch fails, so
     * {@link SsoProviderConfigMapper#isSamlDraft} leaves it a DRAFT; the sweep skips DRAFTs, so its
     * {@code metadata_confirmed_at} never moves; and this predicate reads exactly that column, so the re-arm above can
     * never fire for it. Neither half is wrong on its own, and neither was relaxed to paper over the join.
     *
     * <p>
     * The console's Entra SAML tile makes that shape reachable, and what closes it is a second write rather than a
     * change to either half. The Connect step's freshness verdict carries a re-check that re-drives
     * {@code SsoConnectionService#update} with an empty provider configuration. That body names no URL, and both
     * branches of {@link #urlFor} arrive at the same address the row already holds anyway: a Microsoft directory
     * rebuilds it in {@link #derivedUrl} from the stored tenant and application id, and every other vendor keeps it
     * through {@link #suppliedOrStoredUrl}'s fallback to {@code storedMetadataUrl}. So the fetch above runs again
     * against the same address, and a first confirmation is earned the moment the customer's endpoint comes up - with
     * no document typed, which is the whole point of that tile. {@link SsoWatchUnit} carries the same note beside the
     * filter, including why sweeping DRAFTs was rejected, since either end is a plausible place to arrive from.
     */
    private static Instant confirmedBefore(SamlMetadataRequest request, String url) {

        return url.equals(request.storedMetadataUrl()) ? request.storedMetadataConfirmedAt() : null;
    }

    /**
     * Derived for a Microsoft directory, supplied and guarded for everybody else, and null when there is nothing to
     * derive from - which leaves the connection working from its pasted document exactly as it does today.
     */
    private static String urlFor(SamlMetadataRequest request, String applicationId) {

        if (request.provider().federatesMicrosoftDirectory()) {
            return derivedUrl(request, applicationId);
        }
        return suppliedOrStoredUrl(request);
    }

    /**
     * What the body says, or what the row already holds when the body says nothing - the counterpart of
     * {@link #applicationIdOf} one field over, and for the identical reason.
     *
     * <p>
     * Without the fallback every update that did not restate the URL would take it away, and the console restates it on
     * no body at all: {@code ConnectHandback} posts {@code providerConfig: { samlMetadataXml }} and nothing else, so
     * every pasted document would silently wipe the descriptor URL and all three freshness columns with it.
     */
    private static String suppliedOrStoredUrl(SamlMetadataRequest request) {

        refuseSuppliedApplicationId(request.config().samlApplicationId(), request.provider());
        var supplied = suppliedUrl(request.config().samlMetadataUrl());
        return supplied != null ? supplied : request.storedMetadataUrl();
    }

    /**
     * The application id is not made mandatory here, although the console's Entra SAML tile now requires one and every
     * connection created from it therefore derives an address. What this path still has to serve is a connection
     * carrying none: one created before that tile existed, or written straight through the API. It has nothing to
     * derive from and goes on brokering from the document its administrator pasted.
     */
    private static String derivedUrl(SamlMetadataRequest request, String applicationId) {

        refuseSuppliedUrl(request.config().samlMetadataUrl(), request.provider());
        if (!StringUtils.hasText(applicationId) || !StringUtils.hasText(request.aadTenantId())) {
            return null;
        }
        try {
            return EntraFederationMetadataUrl.of(request.aadTenantId().strip(), applicationId.strip());
        } catch (IllegalArgumentException notAGuid) {
            throw new ValidationException(INVALID,
                    "The Entra directory and application ids must both be GUIDs: the metadata address is built from "
                            + "them, and a value that is not one cannot name an application registration.");
        }
    }

    private static String suppliedUrl(String url) {

        if (!StringUtils.hasText(url)) {
            return null;
        }
        var trimmed = url.strip();
        PublicHttpsUrl.require(trimmed, INVALID, "The SAML metadata URL");
        return trimmed;
    }

    private static void refuseSuppliedUrl(String url, IdpProvider provider) {

        if (StringUtils.hasText(url)) {
            throw new ValidationException("SSO_CONFIG_MISMATCH", "providerConfig.samlMetadataUrl is not accepted on an "
                    + provider + " connection: it is derived from aadTenantId and the application id, because Keycloak "
                    + "fetches it from inside the private network where no outbound guard can see it. Omit it.");
        }
    }

    /**
     * The mirror image of {@link #refuseSuppliedUrl}: an application id names a registration in a Microsoft directory
     * and there is nothing for one to mean on a vendor that publishes its own descriptor URL.
     *
     * <p>
     * Refused rather than dropped, which is this file's doctrine everywhere - {@link #refuseSuppliedUrl} above and
     * {@link OidcIssuerSource#resolvedInto} one protocol over both refuse - and for the one reason that matters here:
     * {@code samlApplicationId} is a public API field, and silently ignoring it would let an administrator believe they
     * had recorded a registration the connection never had.
     */
    private static void refuseSuppliedApplicationId(String applicationId, IdpProvider provider) {

        if (StringUtils.hasText(applicationId)) {
            throw new ValidationException("SSO_CONFIG_MISMATCH",
                    "providerConfig.samlApplicationId is not accepted on a " + provider + " connection: it names an "
                            + "application registration in a Microsoft directory, and this connection publishes its "
                            + "own metadata address. Omit it.");
        }
    }

    /** What the body says, or what the row already holds when the body says nothing. */
    private static String applicationIdOf(SamlMetadataRequest request) {

        var supplied = request.config().samlApplicationId();
        return StringUtils.hasText(supplied) ? supplied : request.storedApplicationId();
    }

    /**
     * This class is the sole author of both fields, and the caller writes what it returns without second-guessing it.
     *
     * <p>
     * A path that does not settle the application id hands back the value the row already holds rather than the one the
     * body sent. Both halves matter: an application id arriving on an OIDC body must never reach
     * {@code provider_client_id}, where it would name the wrong thing entirely - that column carries the OIDC client id
     * on an OIDC connection, written by {@link OidcCredentialSource} - and a write that settles nothing must not clear
     * a value that is already there.
     *
     * <p>
     * The application id survives a directory that has no derivable URL. It records which registration at the provider
     * this connection federates, which is true whether or not the second half of the address is known yet.
     */
    private static SsoProviderConfig withDescriptor(SsoProviderConfig config, String brokeredUrl, String applicationId,
            String document) {

        return new SsoProviderConfig(config.oidc(), document, brokeredUrl, applicationId);
    }
}
