package dev.axonia.broker.adapter.out.keycloak;

import java.util.List;
import java.util.Map;

import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.ConnectionCheck;
import dev.axonia.broker.domain.SamlTrustRoot;
import dev.axonia.broker.domain.SsoProtocol;

/**
 * The SAML half of {@link BrokerConfigAssertions}: every key whose Keycloak default is wrong for brokering, plus the
 * one rule that has two correct answers.
 *
 * <p>
 * Split out because {@link BrokerConfigAssertions} states the rule that this family keeps growing under - every key
 * provisioning writes gets an assertion here - and it had reached the complexity ceiling that rule guarantees it will
 * reach again. Nothing about the checks changed in the move; they are still run in order, by that class, as one of the
 * provider-configuration rules.
 */
final class SamlBrokerConfigAssertions {

    private SamlBrokerConfigAssertions() {
    }

    /**
     * {@code validateSignature} is the one that matters most: left at its default, Keycloak accepts an unsigned
     * assertion, so anyone able to POST to the broker endpoint could be signed in as any user in the customer's domain.
     */
    static ConnectionCheck of(BrokerVerification v, Map<String, String> config) {

        if (v.spec().protocol() != SsoProtocol.SAML) {
            return null;
        }
        return BrokerConfigAssertions.firstViolation(
                List.of(() -> BrokerConfigAssertions.requireConfig(v, config, "validateSignature", "true"),
                        () -> BrokerConfigAssertions.requireConfig(v, config, "wantAssertionsSigned", "true"),
                        () -> BrokerConfigAssertions.requireConfig(v, config, "postBindingResponse", "true"),
                        () -> BrokerConfigAssertions.requireConfig(v, config, "postBindingAuthnRequest", "true"),
                        () -> BrokerConfigAssertions.requireConfig(v, config, "entityId", v.expectedSpEntityId()),
                        () -> BrokerConfigAssertions.requirePresent(v, config, "idpEntityId"),
                        () -> validatingKeysPresent(v, config), () -> trustRootAgrees(v, config),
                        () -> BrokerConfigAssertions.requirePresent(v, config, "nameIDPolicyFormat")));
    }

    /**
     * A connection must have something to validate an assertion's signature against, and there are two ways to have it.
     *
     * <p>
     * A pasted connection carries the certificates on the row as {@code signingCertificate}. One provisioned from a
     * metadata descriptor carries none at all and is not missing anything: Keycloak downloads and caches them from
     * {@code metadataDescriptorUrl} itself and refreshes them on its own schedule. Demanding the static value from
     * both, as this once did, would have reported every descriptor-URL connection unhealthy forever - a check
     * disagreeing with what provisioning writes, which is the exact shape of failure these assertions exist to prevent.
     */
    private static ConnectionCheck validatingKeysPresent(BrokerVerification v, Map<String, String> config) {

        if ("true".equals(config.get("useMetadataDescriptorUrl"))) {
            return BrokerConfigAssertions.requirePresent(v, config, "metadataDescriptorUrl");
        }
        return BrokerConfigAssertions.requirePresent(v, config, "signingCertificate");
    }

    /**
     * The row's {@link SamlTrustRoot} is a claim about what Keycloak validates against, written by the save that handed
     * the configuration over, and nothing else in the build can see whether it is still true. It decides whether a SAML
     * sign-in may prove a Microsoft directory, so a row saying DESCRIPTOR_URL beside a Keycloak holding a pasted
     * certificate is exactly the state the proof must never be granted in. A row with no recorded root claims nothing.
     */
    private static ConnectionCheck trustRootAgrees(BrokerVerification v, Map<String, String> config) {

        var recorded = v.spec().samlTrustRoot();
        if (recorded == null) {
            return null;
        }
        var fetchesItsOwn = "true".equals(config.get("useMetadataDescriptorUrl"));
        var held = fetchesItsOwn ? SamlTrustRoot.DESCRIPTOR_URL : SamlTrustRoot.PASTED_CERTIFICATE;
        if (held != recorded) {
            var evidence = fetchesItsOwn ? "useMetadataDescriptorUrl is on" : "a signingCertificate is held";
            return ConnectionCheck.unhealthy("Provider '" + v.alias() + "' records trust root " + recorded
                    + " but in Keycloak " + evidence + ": save the connection again so the two agree");
        }
        return descriptorAddressAgrees(v, config, recorded);
    }

    /**
     * The flag agreeing is not the whole claim. What the row records on {@code DESCRIPTOR_URL} is that Keycloak
     * downloads its validating certificates from the address axonia derived, so a Keycloak fetching diligently from
     * somebody else's address satisfies the flag and defeats the point of it: the certificates would be whoever
     * publishes that document's, and the tenant proof rests on them being Microsoft's.
     *
     * <p>
     * Only asked of a row that names an address. A null one is left uncompared for the same reason a null root is:
     * there is no claim to check.
     */
    private static ConnectionCheck descriptorAddressAgrees(BrokerVerification v, Map<String, String> config,
            SamlTrustRoot recorded) {

        var recordedUrl = v.spec().samlMetadataUrl();
        if (recorded != SamlTrustRoot.DESCRIPTOR_URL || recordedUrl == null) {
            return null;
        }
        var heldUrl = config.get("metadataDescriptorUrl");
        if (recordedUrl.equals(heldUrl)) {
            return null;
        }
        return ConnectionCheck.unhealthy("Provider '" + v.alias() + "' records descriptor address " + recordedUrl
                + " but Keycloak fetches from " + heldUrl + ": save the connection again");
    }
}
