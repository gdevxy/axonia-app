package dev.axonia.broker.application;

import org.springframework.stereotype.Service;

import dev.axonia.broker.application.port.out.BackfillLedger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Fills {@code platform_account} with everybody Keycloak held before the table shipped, once across every replica and
 * every start: {@link BackfillLedger} records completion durably and leases the run while it is in progress. An
 * unreachable Keycloak or any other failure is logged and records nothing, and the next start retries.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RealmAccountBackfill {

    private final BackfillLedger ledger;
    private final RealmAccountImport realmImport;

    public void runOnce() {

        try {
            var outcome = ledger.runOnce(realmImport::importRealm);
            log.info("Platform account backfill: {}", outcome);
        } catch (RuntimeException failure) {
            log.warn("Platform account backfill did not complete; it is retried on the next start", failure);
        }
    }
}
