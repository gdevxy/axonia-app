package dev.axonia.broker.domain;

import java.time.Instant;

import dev.axonia.broker.api.ConnectionTestOutcome;

/**
 * Has this connection been handed over to the customer's identity provider?
 *
 * <p>
 * The third step of the console's guided setup, and the one place in that walk where a tick does not mean the same
 * thing on both protocols. A reader has to know which, because the whole design rests on a tick meaning axonia checked
 * something.
 *
 * <p>
 * <strong>SAML is checked.</strong> Handing the connection over consists of the customer publishing their IdP metadata
 * and axonia receiving it; {@code samlSsoUrl} is the record that a document arrived and parsed, so its presence is
 * evidence rather than a claim.
 *
 * <p>
 * <strong>OIDC is proved by a sign-in that already happened.</strong> What has to happen there is that the customer
 * registers axonia's callback URL as a redirect URI inside <em>their</em> OIDC client, and no request from here can see
 * the inside of somebody else's client. An OpenID provider refuses an unregistered {@code redirect_uri} before it
 * issues anything at all, so a brokered test that came back with an identity could not have happened unless the
 * callback was registered. That is the check.
 *
 * <p>
 * {@code callbackAcknowledgedAt} is history, not a second ground a caller can still create. It was stamped by a console
 * button an administrator pressed to assert they had registered the URL, and that button and the route behind it are
 * gone: an assertion is not a check, and the sign-in test one step later proves the same fact or fails. It is still
 * read here because rows carrying a real stamp exist and their walk must not un-finish, and for no other reason. Never
 * grow a route that writes it again, and never grow one that claims to have verified it.
 */
public final class ConnectionHandover {

    private ConnectionHandover() {
    }

    /**
     * True when the metadata came back (SAML), or when an administrator acknowledged the callback or a brokered sign-in
     * test passed (OIDC).
     */
    public static boolean of(SsoProtocol protocol, String samlSsoUrl, Instant callbackAcknowledgedAt,
            ConnectionTestOutcome lastTestOutcome) {

        if (protocol == SsoProtocol.SAML) {
            return samlSsoUrl != null && !samlSsoUrl.isBlank();
        }
        return callbackAcknowledgedAt != null || lastTestOutcome == ConnectionTestOutcome.PASSED;
    }
}
