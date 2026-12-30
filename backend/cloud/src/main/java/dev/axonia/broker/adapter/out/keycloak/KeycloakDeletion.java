package dev.axonia.broker.adapter.out.keycloak;

import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * The one rule every delete against the Keycloak admin API here follows: a 404 is success.
 *
 * <p>
 * These operations are stated as the end state they produce rather than as the change they make - the identity provider
 * is gone, the member is not linked on this alias - so a resource that is already absent is already in the state the
 * caller asked for. Answering otherwise would make an ordinary retry, and every second caller of an idempotent port,
 * fail on work that had already succeeded.
 *
 * <p>
 * Stated once because both callers are destructive and their {@code exchange} handlers were becoming the same eight
 * lines: {@link KeycloakIdentityBrokerAdapter} deleting a connection's identity providers, and
 * {@link KeycloakFederatedIdentities} breaking one member's link. A copy that drifted would not be visibly wrong - it
 * would simply start raising on a delete that had nothing left to do.
 */
final class KeycloakDeletion {

    private KeycloakDeletion() {
    }

    /**
     * @param request
     *            a fully composed DELETE, not yet executed
     * @param what
     *            what is being deleted, for the failure message only
     */
    static void whereAbsenceIsSuccess(RestClient.RequestHeadersSpec<?> request, String what) {

        request.exchange((outgoing, response) -> {
            var status = response.getStatusCode();
            if (status.is2xxSuccessful() || status == HttpStatus.NOT_FOUND) {
                return null;
            }
            throw new RestClientException("DELETE " + what + " failed: " + status);
        });
    }
}
