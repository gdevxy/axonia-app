package dev.axonia.broker.application;

import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.shared.api.metrics.IntegrationMetrics.Integration;
import dev.axonia.shared.api.metrics.MeterContribution;
import dev.axonia.shared.api.schedule.SweepHeartbeat.Sweep;

/** What the broker records: its sweeps, the Admin API it drives, and the discovery documents it fetches. */
@Component
public final class BrokerMeters implements MeterContribution {

    public static final Sweep EMAIL_DOMAIN_RELEASE = new Sweep("email-domain-release");
    public static final Sweep IDENTITY_ORGANIZATION_REMOVAL = new Sweep("identity-organization-removal");
    public static final Sweep SSO_WATCH = new Sweep("sso-watch");

    public static final Sweep SUCCESSION_RETENTION = new Sweep("succession-retention");

    public static final Integration KEYCLOAK = new Integration("keycloak");

    /**
     * Fetching an OpenID provider's discovery document to decide whether an SSO connection's issuer answers at all. One
     * fixed tag for what is in principle one host per tenant, since the issuer is typed by whoever configures the
     * connection: the same low-cardinality-by-construction reason the open {@code chat} tag gives customer-configured
     * webhook URLs.
     */
    public static final Integration SSO_DISCOVERY = new Integration("sso-discovery");

    @Override
    public List<Sweep> sweeps() {

        return List.of(EMAIL_DOMAIN_RELEASE, IDENTITY_ORGANIZATION_REMOVAL, SSO_WATCH, SUCCESSION_RETENTION);
    }

    @Override
    public List<Integration> integrations() {

        return List.of(KEYCLOAK, SSO_DISCOVERY);
    }
}
