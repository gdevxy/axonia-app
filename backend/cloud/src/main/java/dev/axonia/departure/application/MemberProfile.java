package dev.axonia.departure.application;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.api.UserDirectory.DirectoryUser;
import dev.axonia.identity.api.UserDirectory.MemberStatus;
import lombok.RequiredArgsConstructor;

/** One person's profile, empty where the directory would answer with a stand-in for somebody it does not hold. */
@Component
@RequiredArgsConstructor
class MemberProfile {

    private final UserDirectory userDirectory;

    Optional<DirectoryUser> of(String organizationId, String subject) {

        return userDirectory.byIds(organizationId, List.of(subject)).stream()
                .filter(user -> user.status() != MemberStatus.ERASED).findFirst();
    }
}
