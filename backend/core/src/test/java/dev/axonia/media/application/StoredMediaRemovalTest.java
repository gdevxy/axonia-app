package dev.axonia.media.application;

import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import dev.axonia.CoreSpringBootTest;
import dev.axonia.RoleConnectedTestSupport;
import dev.axonia.identity.application.port.out.ClaimPhotoSource;
import dev.axonia.media.api.MediaStorage;
import dev.axonia.media.api.StoredMediaRemoval;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** As the roles that run in production: one sees a single Organization's removals, the sweep's finds them all. */
@CoreSpringBootTest
class StoredMediaRemovalTest extends RoleConnectedTestSupport {

    private static final String ACME = "removal-acme";
    private static final String NORTHWIND = "removal-northwind";

    @Autowired
    private StoredMediaRemoval storedMedia;

    @Autowired
    private StoredMediaRemovalSweep sweep;

    @Autowired
    private TransactionTemplate transactions;

    @MockitoBean
    private MediaStorage mediaStorage;

    /** Only so that this class shares the context of {@code AvatarSyncRlsTest}. */
    @MockitoBean
    private ClaimPhotoSource photos;

    @AfterEach
    void removeWhatThisClassWrote() throws SQLException {

        SecurityContextHolder.clearContext();
        asOwner("DELETE FROM stored_media_removal");
    }

    @Test
    void anImageGoesOnceTheChangeIsCommitted() throws SQLException {

        // when
        OrganizationScope.runAs(ACME, () -> transactions.executeWithoutResult(_ -> {
            storedMedia.remove(ACME, List.of("a.png", "b.png"));
            verifyNoInteractions(mediaStorage);
        }));

        // then
        verify(mediaStorage).delete("a.png");
        verify(mediaStorage).delete("b.png");
        sweep.tick();
        assertThat(pending()).isZero();
    }

    @Test
    void anImageStaysWhenTheChangeIsNotCommitted() throws SQLException {

        // when
        OrganizationScope.runAs(ACME, () -> transactions.executeWithoutResult(status -> {
            storedMedia.remove(ACME, "a.png");
            status.setRollbackOnly();
        }));

        // then
        verifyNoInteractions(mediaStorage);
        assertThat(pending()).isZero();
    }

    @Test
    void anImageTheStoreDidNotDeleteIsTriedAgainUntilItIsGone() throws SQLException {

        // given
        doThrow(new IllegalStateException("store down")).when(mediaStorage).delete("a.png");
        remove(ACME, "a.png");
        remove(NORTHWIND, "b.png");

        // when the store is still down for one of them
        sweep.tick();

        // then
        assertThat(countAsOwner("SELECT count(*) FROM stored_media_removal WHERE media_key = 'a.png'")).isOne();
        assertThat(pending()).isOne();

        // when it is back
        doNothing().when(mediaStorage).delete("a.png");
        clearInvocations(mediaStorage);
        sweep.tick();

        // then
        verify(mediaStorage).delete("a.png");
        assertThat(pending()).isZero();
    }

    @Test
    void askingTwiceForOneImageIsOneRemoval() throws SQLException {

        // when
        remove(ACME, "a.png");
        remove(ACME, "a.png");

        // then
        assertThat(pending()).isOne();
    }

    @Test
    void nothingToRemoveWritesNothing() throws SQLException {

        // when
        remove(ACME, null);
        OrganizationScope.runAs(ACME,
                () -> transactions.executeWithoutResult(_ -> storedMedia.remove(ACME, List.of())));

        // then
        assertThat(pending()).isZero();
        verifyNoInteractions(mediaStorage);
    }

    @Test
    void aRemovalNeedsTheTransactionOfTheChange() {

        assertThatThrownBy(() -> storedMedia.remove(ACME, "a.png"))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private void remove(String organizationId, String key) {

        OrganizationScope.runAs(organizationId,
                () -> transactions.executeWithoutResult(_ -> storedMedia.remove(organizationId, key)));
    }

    private static long pending() throws SQLException {

        return countAsOwner("SELECT count(*) FROM stored_media_removal");
    }
}
