package dev.axonia.keycloak.linking;

import java.util.List;

import org.keycloak.Config;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.models.AuthenticationExecutionModel.Requirement;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderConfigProperty;

/** Registers {@link SuccessionLinkAuthenticator} so a first-broker-login flow can name it. */
public class SuccessionLinkAuthenticatorFactory implements AuthenticatorFactory {

    /** The provider id backend/keycloak/configure-first-broker-login.sh puts into the flow. */
    public static final String PROVIDER_ID = "axonia-succession-link";

    /**
     * ALTERNATIVE or off, and deliberately not REQUIRED. A miss here is {@code attempted()}, which under REQUIRED fails
     * the subflow rather than falling through - so an operator picking REQUIRED in the admin console would break
     * first-broker-login for every genuinely new member. A choice the console must never offer is better removed than
     * documented.
     */
    private static final Requirement[] REQUIREMENT_CHOICES = {Requirement.ALTERNATIVE, Requirement.DISABLED};

    @Override
    public String getId() {
        return PROVIDER_ID;
    }

    @Override
    public String getDisplayType() {
        return "Link A Member Of The Connection This One Succeeds";
    }

    @Override
    public String getHelpText() {
        return "Links the arriving brokered identity to the member who used to arrive through the connection this one "
                + "succeeds, matched on the address the customer declared moved. Runs only while that customer's "
                + "succession window is open, and only for a member already federated on the predecessor connection. "
                + "Falls through in every other case.";
    }

    @Override
    public String getReferenceCategory() {
        return "Broker";
    }

    @Override
    public boolean isConfigurable() {
        return false;
    }

    @Override
    public boolean isUserSetupAllowed() {
        return false;
    }

    @Override
    public Requirement[] getRequirementChoices() {
        return REQUIREMENT_CHOICES.clone();
    }

    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        return List.of();
    }

    @Override
    public Authenticator create(KeycloakSession session) {
        return new SuccessionLinkAuthenticator();
    }

    @Override
    public void init(Config.Scope config) {
        // No configuration to read.
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {
        // Nothing to warm.
    }

    @Override
    public void close() {
        // No resources held.
    }
}
