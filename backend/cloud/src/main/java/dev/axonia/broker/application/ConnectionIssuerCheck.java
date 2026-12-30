package dev.axonia.broker.application;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import dev.axonia.broker.application.port.out.OpenIdDiscovery;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoProtocol;
import lombok.RequiredArgsConstructor;

/**
 * Did anything answer where this connection says its identity provider lives?
 *
 * <p>
 * The console's guided setup ticks a step only when axonia checked something, and this is the check behind the
 * credentials step. It is deliberately the weakest useful one: it proves a provider is there and says it is the issuer
 * the administrator named, and nothing more. It cannot prove the client id is right, the secret is right, or that
 * anybody can actually sign in - the brokered sign-in test two steps later is what proves that. What it does catch is
 * the failure that costs the most time, because it looks like nothing: a typo in the issuer, or a provider that was
 * never published, both of which otherwise surface as an opaque broker error much later in the walk.
 *
 * <p>
 * The two protocols reach the same question by different routes, and only one of them leaves the process.
 *
 * <p>
 * <strong>OIDC</strong> fetches the provider's own discovery document through {@link OpenIdDiscovery} and requires the
 * {@code issuer} it declares to be the issuer this connection is configured with. Requiring the match, rather than
 * settling for any 200, is the point: {@code https://login.acme.example} typed where
 * {@code https://login.acme.example/realms/staff} was meant frequently answers 200 from a load balancer, a marketing
 * site or the provider's own tenant-picker, and a bare reachability check would tick the step for all three. The
 * comparison is exact but for a trailing slash - OpenID Connect Core requires the returned issuer to be identical to
 * the one used, so case-folding it here would accept a provider that is out of spec and hide the defect.
 *
 * <p>
 * <strong>SAML</strong> asks nothing of the network. A SAML IdP has no discovery document to fetch and no endpoint that
 * answers an unauthenticated GET usefully; what stands in for it is the metadata document the customer handed over,
 * which {@link SamlMetadataParser} has already parsed into an SSO destination and a signing certificate before the
 * connection could be written at all. {@link SsoConnectionRecord#getSamlSsoUrl()} is the record that this happened, so
 * its presence is the checked fact - and its absence is a draft whose metadata has never arrived.
 *
 * <p>
 * {@link Verdict#NOT_CHECKABLE} exists so that "axonia has never checked" stays distinguishable from "axonia checked
 * and nothing answered". Storing {@code false} for a connection with nothing to check would report a check that never
 * ran, which is the one thing this whole derivation exists to stop doing.
 */
@Component
@RequiredArgsConstructor
public class ConnectionIssuerCheck {

    private final OpenIdDiscovery discovery;
    private final Clock clock;

    /** What one run of the check found. */
    public enum Verdict {

        /** A provider answered, and named itself the issuer this connection is configured with. */
        ANSWERED,

        /** Nothing usable answered: no provider, a refusal, an unreachable host, or somebody else's issuer. */
        NO_ANSWER,

        /**
         * There was nothing to check, so nothing was learned and the stored verdict must be left exactly as it was.
         *
         * <p>
         * Two ways in, and they are the same shape. An OIDC connection written before the issuer was recorded on the
         * row carries no issuer to fetch, and the next time it is saved it will carry one. A SAML connection that has
         * never held metadata carries nothing to parse - the state the console explicitly offers as the way to start
         * one, since the metadata arrives at the Connect step. Neither has been asked anything, and stamping either
         * {@code false} draws a not-yet-supplied input as a failed check, which is the defect this derivation exists to
         * stop making.
         */
        NOT_CHECKABLE
    }

    /**
     * The connection with this run's verdict stamped on it, or unchanged when the run learned nothing.
     *
     * <p>
     * Two ways to learn nothing, and both leave the stored verdict alone rather than write {@code false}. A connection
     * with no issuer recorded was never asked, and reporting an unasked question as a failed one is the lie this whole
     * derivation exists to stop. A run that <em>throws</em> is the same case seen from the other side, and it is why
     * the call is wrapped at all: {@link #verdictFor} is written not to throw for an unreachable provider, but this
     * also runs at the end of every connection create and update, and a configuration write must never be lost because
     * somebody else's server was broken.
     */
    public SsoConnectionRecord stamped(SsoConnectionRecord connection) {

        try {
            return switch (verdictFor(connection)) {
                case ANSWERED -> stamp(connection, true);
                case NO_ANSWER -> stamp(connection, false);
                case NOT_CHECKABLE -> connection;
            };
        } catch (RuntimeException checkFailed) {
            return connection;
        }
    }

    private SsoConnectionRecord stamp(SsoConnectionRecord connection, boolean reachable) {

        return connection.toBuilder().issuerReachable(reachable).issuerCheckedAt(clock.instant()).build();
    }

    /** Runs the check for {@code connection} without writing anything. Never throws for an unreachable provider. */
    public Verdict verdictFor(SsoConnectionRecord connection) {

        if (connection.getProtocol() == SsoProtocol.SAML) {
            return samlVerdict(connection);
        }
        return oidcVerdict(connection.getOidcIssuer());
    }

    /**
     * Metadata that has never arrived is not metadata that failed, and the two are told apart by the stored verdict
     * rather than by the status word.
     *
     * <p>
     * A connection that has never been asked carries a null verdict, which is exactly the fresh SAML draft the create
     * dialog invites. One that had metadata and lost it carries a verdict already, and that one must go to
     * {@code NO_ANSWER}: clearing a document is a real change to a real fact, and leaving the earlier {@code true}
     * standing would keep two ticks alive for a document the connection no longer holds.
     */
    private static Verdict samlVerdict(SsoConnectionRecord connection) {

        if (StringUtils.hasText(connection.getSamlSsoUrl())) {
            return Verdict.ANSWERED;
        }
        return connection.getIssuerReachable() == null ? Verdict.NOT_CHECKABLE : Verdict.NO_ANSWER;
    }

    private Verdict oidcVerdict(String issuer) {

        if (!StringUtils.hasText(issuer)) {
            return Verdict.NOT_CHECKABLE;
        }
        return discovery.issuerAt(issuer).filter(declared -> isTheSameIssuer(declared, issuer))
                .map(declared -> Verdict.ANSWERED).orElse(Verdict.NO_ANSWER);
    }

    private static boolean isTheSameIssuer(String declared, String configured) {

        return withoutTrailingSlash(declared).equals(withoutTrailingSlash(configured.strip()));
    }

    private static String withoutTrailingSlash(String url) {

        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
