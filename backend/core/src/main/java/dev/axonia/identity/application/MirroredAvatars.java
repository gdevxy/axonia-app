package dev.axonia.identity.application;

import java.io.ByteArrayInputStream;
import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.domain.AvatarPhoto;
import dev.axonia.identity.domain.AvatarSyncUpdate;
import dev.axonia.identity.domain.UserAccount;
import dev.axonia.media.api.MediaKeys;
import dev.axonia.media.api.MediaStorage;
import dev.axonia.media.api.StoredMediaRemoval;
import lombok.RequiredArgsConstructor;

/** The photo axonia mirrors for a member. The one it replaces goes with the same change. */
@Component
@RequiredArgsConstructor
class MirroredAvatars {

    private final UserStore userStore;
    private final MediaStorage mediaStorage;
    private final StoredMediaRemoval storedMedia;
    private final Clock clock;

    /** A member erased since the photo was asked for has no profile left to show it, so the photo goes too. */
    @Transactional
    public void replace(UserAccount user, AvatarPhoto photo, String etag) {

        var bytes = photo.bytes();
        var key = MediaKeys.avatar(user.organizationId(), photo.contentType());
        mediaStorage.store(key, new ByteArrayInputStream(bytes), photo.contentType(), bytes.length);
        var shown = userStore.updateSyncedAvatar(AvatarSyncUpdate.builder().organizationId(user.organizationId())
                .userId(user.userId()).avatarMediaKey(key).avatarEtag(etag).avatarSyncedAt(clock.instant()).build());
        storedMedia.remove(user.organizationId(), shown ? user.avatarMediaKey() : key);
    }

    @Transactional
    public void clear(UserAccount user) {

        userStore.clearSyncedAvatar(user.organizationId(), user.userId(), clock.instant());
        storedMedia.remove(user.organizationId(), user.avatarMediaKey());
    }
}
