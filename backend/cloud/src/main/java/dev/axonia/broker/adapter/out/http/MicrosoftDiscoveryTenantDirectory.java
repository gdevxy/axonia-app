package dev.axonia.broker.adapter.out.http;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import dev.axonia.broker.application.port.out.MicrosoftTenantDirectory;
import dev.axonia.broker.configuration.MicrosoftDiscoveryConfig;
import dev.axonia.shared.api.metrics.IntegrationMetrics;

/**
 * Reads Microsoft's own OpenID discovery document for a domain and takes the directory id out of its issuer.
 *
 * <p>
 * Measured against the live endpoint on 2026-09-05: a domain in a tenant answers 200 with {@code "issuer":
 * "https://login.microsoftonline.com/{tenant}/v2.0"}, and a domain in none answers 400 {@code AADSTS90002}. Both the
 * initial {@code *.onmicrosoft.com} name and a custom verified domain resolve, which is what makes this usable as a
 * proof: Microsoft issues the first itself and binds the second only after running its own DNS verification.
 *
 * <p>
 * Every non-answer collapses to empty. A 400 is the honest "no such tenant"; a timeout or a 500 is Microsoft being
 * unreachable, and neither is a reason to tell a caller their domain is owned by somebody. Failing closed here costs a
 * retry; failing open would hand out a proof.
 *
 * <p>
 * The domain is chosen by whoever is claiming it, so the lookup must be bounded the way
 * {@link dev.axonia.broker.application.port.out.TxtRecords TxtRecords} bounds its own. {@link MicrosoftDiscoveryConfig}
 * builds the client from the auto-configured {@code RestClient.Builder}, so it carries the application's
 * {@code spring.http.clients.read-timeout} ceiling.
 */
@Component
public class MicrosoftDiscoveryTenantDirectory implements MicrosoftTenantDirectory {

    /** The v2.0 issuer, whose single path segment before /v2.0 is the directory id. */
    private static final Pattern ISSUER = Pattern.compile("^https://[^/]+/([0-9a-fA-F-]{36})/v2\\.0/?$");

    private final RestClient restClient;

    MicrosoftDiscoveryTenantDirectory(@Qualifier("microsoftDiscoveryRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public Optional<String> tenantOf(String domain) {

        if (domain == null || domain.isBlank()) {
            return Optional.empty();
        }
        return discovered(domain.strip().toLowerCase(Locale.ROOT)).map(Discovery::issuer)
                .flatMap(MicrosoftDiscoveryTenantDirectory::tenantIn);
    }

    /**
     * A 400 is the routine "this domain belongs to no tenant" answer, not a fault of the Microsoft login endpoint the
     * token flow also calls. {@link IntegrationMetrics#EXPECTED_STATUS} says so at the call, the same way
     * {@code EntraPhotoSource} marks Graph's 404, so the shared {@code entra} failure counter is not driven by every
     * lookup of a domain outside a Microsoft tenant. A timeout or a 500 carries no such attribute and still counts.
     */
    private Optional<Discovery> discovered(String domain) {

        try {
            return restClient.get().uri("/{domain}/v2.0/.well-known/openid-configuration", domain)
                    .attribute(IntegrationMetrics.EXPECTED_STATUS, HttpStatus.BAD_REQUEST)
                    .exchange((request, response) -> response.getStatusCode().is2xxSuccessful()
                            ? Optional.ofNullable(response.bodyTo(Discovery.class))
                            : Optional.<Discovery>empty());
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    /**
     * Called only from {@code tenantOf}'s {@code .map(Discovery::issuer).flatMap(...)} chain, where {@code Optional}'s
     * own null-collapsing {@code map} already turns a discovery document with no {@code issuer} field into an empty
     * {@code Optional} before this is ever reached - so {@code issuer} here is never null.
     */
    private static Optional<String> tenantIn(String issuer) {

        var matcher = ISSUER.matcher(issuer);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    record Discovery(String issuer) {
    }
}
