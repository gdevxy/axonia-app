package dev.axonia.keycloak.assertion;

import org.jboss.logging.Logger;
import org.keycloak.broker.provider.BrokeredIdentityContext;

import io.micrometer.core.instrument.Metrics;

/** Somebody who signs in to one account while another holds their address: support can see that it happens. */
final class KeptApart {

    static final String METER = "axonia.keycloak.accounts.kept.apart";

    private static final Logger LOG = Logger.getLogger(KeptApart.class);
    private static final String RECORDED = "axonia.kept-apart";

    private KeptApart() {
    }

    /** Once a sign-in, however often it is settled. */
    static void record(BrokeredIdentityContext context) {

        if (context.getContextData().put(RECORDED, true) == null) {
            LOG.warnf("An account reached through %s stays without an address, because another account holds it",
                    context.getIdpConfig().getAlias());
            Metrics.counter(METER).increment();
        }
    }
}
