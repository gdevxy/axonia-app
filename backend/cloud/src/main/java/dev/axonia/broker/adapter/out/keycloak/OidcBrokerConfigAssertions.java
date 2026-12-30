package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Map;

import dev.axonia.broker.application.OidcBrokerEndpoints;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheck;
import dev.axonia.broker.domain.PublicHttpsUrl;
import dev.axonia.broker.domain.SsoProtocol;

/**
 * The OIDC half of {@link BrokerConfigAssertions}, alongside {@link SamlBrokerConfigAssertions} and split out for the
 * same reason: that class states the rule this family keeps growing under - every key provisioning writes gets an
 * assertion here - and it sits at the complexity ceiling that rule guarantees it will reach again.
 *
 * <p>
 * Each rule below mirrors the rule {@link OidcBrokerEndpoints} applies on the way in, and asks it of what Keycloak is
 * actually holding. That is a different question from the write-path one and the only one that can see a provider
 * edited in Keycloak's own console, one provisioned before the write-path refusal existed, or a key Keycloak accepted
 * and silently discarded.
 *
 * <p>
 * The three endpoints are asserted <strong>conditionally</strong>, on shape rather than on presence, because absence is
 * a state provisioning deliberately writes: a provider that did not answer at write time contributes no endpoint keys
 * at all and the connection is saved regardless, so that an outage at the customer's end does not cost an administrator
 * the connection they were part-way through configuring. Verification runs on that same write, so a presence assertion
 * here would turn that deliberate state into a refused save. What the connection is missing is already reported, by the
 * issuer check stamped on the row by the same request.
 */
public final class OidcBrokerConfigAssertions {

    private OidcBrokerConfigAssertions() {
    }

    static ConnectionCheck of(BrokerVerification v, Map<String, String> config) {

        if (v.spec().protocol() != SsoProtocol.OIDC) {
            return null;
        }
        return BrokerConfigAssertions.firstViolation(List.of(
                () -> BrokerConfigAssertions.requirePresent(v, config, "issuer"),
                () -> publiclyReachable(v, config, "authorizationUrl"), () -> publiclyReachable(v, config, "tokenUrl"),
                () -> publiclyReachable(v, config, "jwksUrl"), () -> signatureValidated(v, config)));
    }

    /**
     * Two of these three are addresses <strong>Keycloak</strong> dereferences from inside the private network - the
     * token POST and the key-set GET - where nothing axonia runs is in the path to see the request, so what is stored
     * is the whole of the control. The rule is {@link PublicHttpsUrl}'s own, asked rather than restated, so this and
     * the write-path refusal cannot drift apart.
     */
    private static ConnectionCheck publiclyReachable(BrokerVerification v, Map<String, String> config, String key) {

        var held = config.get(key);
        if (held == null) {
            return null;
        }
        var violation = PublicHttpsUrl.violationOf(held, "identity provider " + v.alias() + " config " + key);
        return violation == null ? null : ConnectionCheck.unhealthy(violation);
    }

    /**
     * Keycloak defaults an OIDC provider's signature validation to off, exactly as it defaults the SAML one, so a key
     * set held beside a broker that never checks a signature is an ID token accepted unverified. Asked only of a
     * connection that has a key set, because the pair is what provisioning writes: claiming validation against keys
     * Keycloak cannot fetch would refuse every token and read as the customer's fault.
     */
    private static ConnectionCheck signatureValidated(BrokerVerification v, Map<String, String> config) {

        if (config.get("jwksUrl") == null) {
            return null;
        }
        return BrokerConfigAssertions
                .firstViolation(List.of(() -> BrokerConfigAssertions.requireConfig(v, config, "useJwksUrl", "true"),
                        () -> BrokerConfigAssertions.requireConfig(v, config, "validateSignature", "true")));
    }
}
