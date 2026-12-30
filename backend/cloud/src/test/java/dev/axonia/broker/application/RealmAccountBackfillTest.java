package dev.axonia.broker.application;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.web.client.ResourceAccessException;

import dev.axonia.broker.adapter.out.persistence.PlatformAccountBackfillLedgerTest;
import dev.axonia.broker.application.port.out.BackfillLedger;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * One backfill run goes through the ledger. Who it records is {@link RealmAccountImportTest}'s, and what the ledger
 * does with a repeat or a concurrent start is {@link PlatformAccountBackfillLedgerTest}'s.
 */
@MockitoSettings
public class RealmAccountBackfillTest {

    @Mock
    private BackfillLedger ledger;

    @Mock
    private RealmAccountImport realmImport;

    @InjectMocks
    private RealmAccountBackfill sut;

    @Test
    void theLedgerIsHandedTheRealmImportToRun() {

        // given
        when(ledger.runOnce(any())).thenAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return BackfillLedger.Outcome.COMPLETED;
        });

        // when
        sut.runOnce();

        // then
        verify(realmImport).importRealm();
    }

    @Test
    void anUnreachableKeycloakIsLoggedRatherThanRaised() {

        // given
        when(ledger.runOnce(any())).thenThrow(new ResourceAccessException("Keycloak unreachable"));

        // when / then
        assertThatNoException().isThrownBy(sut::runOnce);
    }
}
