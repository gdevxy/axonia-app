package dev.axonia.broker.adapter.out.keycloak;

import java.util.ArrayList;
import java.util.List;

import org.springframework.web.client.HttpClientErrorException;

/**
 * The identity providers one upsert has created, which a failure of that same call deletes. A create counts before it
 * is sent, since one whose answer never arrived may still have been committed, and is taken back only when Keycloak
 * refuses it with 409: another caller then holds the alias, and the provider is theirs.
 */
final class CreatedProviders {

    private final List<String> aliases = new ArrayList<>();

    void write(String alias, boolean exists, Runnable upsert) {
        if (!exists) {
            aliases.add(alias);
        }
        try {
            upsert.run();
        } catch (HttpClientErrorException.Conflict refused) {
            aliases.remove(alias);
            throw refused;
        }
    }

    List<String> aliases() {
        return List.copyOf(aliases);
    }
}
