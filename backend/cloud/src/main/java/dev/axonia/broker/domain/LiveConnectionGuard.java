package dev.axonia.broker.domain;

import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.shared.api.error.ValidationException;

/**
 * Refuses a SAML write that would take away the only thing holding a live connection up.
 *
 * <p>
 * The branch this guards saves the connection as a DRAFT and clears {@code samlSsoUrl}, which is right for a connection
 * that was never brokered and wrong for one that is signing people in. No metadata document is stored on the row -
 * {@code samlMetadataXml} has no column, and neither does {@code idpEntityId} - so a connection demoted that way has
 * nothing left to rebuild itself from: it cannot be repaired without somebody pasting a document, which is exactly the
 * stranded shape the descriptor-URL work exists to remove. Worse, the demotion never calls
 * {@code IdentityBrokerAdmin#upsertConnection} and leaves the {@code sso_connection_domain} rows alone, so Keycloak
 * goes on signing people in through a connection the console now draws as a draft.
 *
 * <p>
 * That is a harder failure than the one {@code SamlMetadataUrlSource}'s class javadoc rejected when it ruled that a
 * fetch answering nothing never fails the write. The rule there is about a customer's endpoint being down, and it still
 * holds: this refusal reads the <em>body</em>, not the fetch. A write carrying a pasted document is accepted whatever
 * the address did, and so is one whose address answered. What is refused is the narrow case of a write left with no
 * document from anywhere, over a row that is currently ENABLED.
 *
 * <p>
 * Its own type rather than a private method on {@code SsoConnectionService} for two reasons, one of them mechanical.
 * The shape is the module's established one for a write-time refusal - {@code DuplicateAliasGuard},
 * {@code EntraTenantGuard}, {@link OidcIssuerSource} and {@code SamlMetadataUrlSource} are all exactly this - so the
 * rule sits beside the refusals its javadoc cites rather than inside the service that happens to call it. And
 * {@code SsoConnectionService} sits on PMD's class-level {@code CyclomaticComplexity} threshold of 40 exactly: the
 * method and its one branch cost 2 points there and failed {@code mvn verify}, which a focused {@code -Dtest=} run
 * never reaches. Anything conditional added to that service now has to leave it the same way.
 *
 * <p>
 * Stateless and static, like {@link OidcIssuerSource} and {@code EntraTenantProof} and unlike the two guards that hold
 * a collaborator, so the service's constructor is unchanged and no caller has to mock a decision that depends on
 * nothing but its argument.
 */
public final class LiveConnectionGuard {

    /**
     * The message an administrator is shown, and every clause of it is a claim about what this write would really do.
     *
     * <p>
     * It deliberately does <strong>not</strong> say the write takes away what Keycloak validates assertions against,
     * which an earlier wording did: the demoting branch never calls the broker, so Keycloak keeps the entity id and
     * sign-on destination it already holds and keeps signing people in with them. What the write really does is drop
     * the row to a draft and clear axonia's own record of where the provider signs people in, leaving the console and
     * the broker describing different things.
     *
     * <p>
     * "None was fetched from a metadata address" rather than "the metadata address served nothing", because a
     * connection resting on a pasted document has no address at all and the write is refused for it too.
     */
    private static final String NEEDS_METADATA = "This connection is signing people in, and this update leaves it "
            + "with no SAML metadata at all: none was pasted, and none was fetched from a metadata address. Saving it "
            + "would drop the connection back to a draft and clear the sign-on address recorded for it, while the "
            + "identity provider in Keycloak went on serving the metadata it already holds. Paste the identity "
            + "provider's metadata, or save again once its metadata address answers.";

    private LiveConnectionGuard() {
    }

    /**
     * Refuses the write when {@code stored} is ENABLED, and returns quietly for every other status.
     *
     * <p>
     * The stored status is the predicate, deliberately, rather than "holds a {@code samlSsoUrl}" or "was brokered". It
     * is the same fact {@code SsoWatchUnit}'s filter tests, and it is the one an administrator sees on the console, so
     * a refusal can be explained in the words the screen already uses. A DRAFT passes straight through, which is what
     * keeps the Connect step's re-check working: that body is exactly this shape, and on a draft it can take nothing
     * away.
     *
     * <p>
     * {@code DISABLED} is not refused. Nothing writes that status to any row today, and a status this rule has never
     * heard of is one it should not be inventing a refusal for - the mirror of the choice {@code SsoWatchUnit} makes
     * one class over, and the right way round to be wrong in both places. Whoever ships a disable action inherits the
     * other side of that: a previously brokered row parked in DISABLED can still be demoted and stranded by this body
     * while Keycloak's copy goes on serving it, so the predicate has to be widened in the same slice.
     *
     * @param stored
     *            the row as it is <em>before</em> this write, never the entity the write is building. The question is
     *            what the connection is today, and a builder already carrying {@code status(DRAFT)} would answer it
     *            with the write's own intention.
     */
    public static void requireSomethingToBrokerFrom(SsoConnectionRecord stored) {

        if (stored.getStatus() == SsoConnectionStatus.ENABLED) {
            throw new ValidationException("SSO_METADATA_REQUIRED", NEEDS_METADATA);
        }
    }
}
