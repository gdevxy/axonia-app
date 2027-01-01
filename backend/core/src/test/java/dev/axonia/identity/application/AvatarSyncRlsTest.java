package dev.axonia.identity.application;

import java.sql.SQLException;
import java.time.Duration;
import java.util.Optional;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.CoreSpringBootTest;
import dev.axonia.RoleConnectedTestSupport;
import dev.axonia.identity.application.port.out.ClaimPhotoSource;
import dev.axonia.identity.domain.AvatarPhoto;
import dev.axonia.media.api.MediaStorage;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The photo is written from a thread of its own, as the role that sees one Organization's rows. */
@CoreSpringBootTest
class AvatarSyncRlsTest extends RoleConnectedTestSupport {

    private static final String ORG = "avatar-org";
    private static final String USER = "avatar-alice";
    private static final String PICTURE = "https://lh3.googleusercontent.com/a/abc";
    private static final String OLD = "avatars/avatar-org/old.jpg";

    @Autowired
    private AvatarSyncService avatarSync;

    @MockitoBean
    private ClaimPhotoSource photos;

    @MockitoBean
    private MediaStorage mediaStorage;

    @BeforeEach
    void aMemberWithAMirroredPhoto() throws SQLException {

        asOwner("INSERT INTO identity_user (organization_id, user_id, display_name, scim_id, avatar_media_key,"
                + " arrival, created_at, updated_at, version) VALUES ('" + ORG + "', '" + USER
                + "', 'Alice', 'scim-avatar-alice', '" + OLD + "', 'FIRST_SIGN_IN', now(), now(), 0)");
    }

    @AfterEach
    void removeWhatThisClassWrote() throws SQLException {

        SecurityContextHolder.clearContext();
        asOwner("DELETE FROM identity_user WHERE organization_id = '" + ORG + "'");
        asOwner("DELETE FROM stored_media_removal WHERE organization_id = '" + ORG + "'");
    }

    @Test
    void aNewPhotoReachesTheProfile() {

        // given
        when(photos.fetch(PICTURE)).thenReturn(Optional.of(new AvatarPhoto(new byte[]{1, 2}, "image/jpeg")));

        // when
        sync();

        // then
        awaitOne("avatar_media_key LIKE 'avatars/%' AND avatar_media_key <> '" + OLD + "'"
                + " AND avatar_synced_at IS NOT NULL");
        verify(mediaStorage, timeout(5_000)).delete(OLD);
    }

    @Test
    void aPhotoThatIsGoneLeavesTheProfile() {

        // given
        when(photos.fetch(any())).thenReturn(Optional.empty());

        // when
        sync();

        // then
        awaitOne("avatar_media_key IS NULL AND avatar_synced_at IS NOT NULL");
        verify(mediaStorage, timeout(5_000)).delete(OLD);
    }

    private void sync() {

        OrganizationScope.runAs(ORG, () -> avatarSync.maybeSync(ORG, USER, PICTURE));
    }

    private static void awaitOne(String condition) {

        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> countAsOwner(
                "SELECT count(*) FROM identity_user WHERE organization_id = '" + ORG + "' AND " + condition) == 1);
    }
}
