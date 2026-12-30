package dev.axonia.identity.application;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.identity.api.EndedMemberships;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.domain.UserAccount;
import dev.axonia.identity.domain.UserSearch;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class UserDirectoryAdapter implements UserDirectory {

    private final UserStore userStore;
    private final EndedMemberships endedMemberships;

    @Override
    @Transactional(readOnly = true)
    public List<DirectoryUser> searchByOrganization(DirectorySearch search) {

        Objects.requireNonNull(search.organizationId(), "organizationId must not be null");
        if (search.page() < 0) {
            throw new IllegalArgumentException("Page index must not be less than zero");
        }
        if (search.size() < 1) {
            throw new IllegalArgumentException("Page size must not be less than one");
        }
        // long arithmetic: page and size are both caller-supplied ints, and their product must not silently wrap
        // before it reaches the OFFSET clause.
        var offset = (long) search.page() * search.size();
        return toDirectoryUsers(UserSearch.builder().organizationId(search.organizationId()).query(search.query())
                .limit(search.size()).offset(offset).includeDeparted(search.includeDeparted()).build());
    }

    @Override
    @Transactional(readOnly = true)
    public List<DirectoryUser> searchMembersByName(String organizationId, Collection<String> userIds, String query,
            int limit) {

        return toDirectoryUsers(memberSearch(organizationId, userIds, query, limit).build());
    }

    @Override
    @Transactional(readOnly = true)
    public List<DirectoryUser> searchPeopleByName(String organizationId, String query, int limit) {

        return toDirectoryUsers(peopleSearch(organizationId, query, limit).build());
    }

    @Override
    @Transactional(readOnly = true)
    public List<DirectoryUser> findPeopleNamedExactly(String organizationId, String reference) {

        var normalized = reference == null ? "" : reference.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return List.of();
        }
        return present(organizationId, userStore.findPeopleNamedExactly(organizationId, normalized)).toList();
    }

    private static UserSearch.UserSearchBuilder peopleSearch(String organizationId, String query, int limit) {

        return UserSearch.builder().organizationId(organizationId).query(query).holdingSubject(true).nameOnly(true)
                .limit(limit).offset(0);
    }

    // A null set would reach the repository as "no restriction" and widen a member search to the whole organization.
    private static UserSearch.UserSearchBuilder memberSearch(String organizationId, Collection<String> userIds,
            String query, int limit) {

        return UserSearch.builder().organizationId(organizationId).query(query)
                .restrictToUserIds(Objects.requireNonNullElse(userIds, List.of())).nameOnly(true).limit(limit)
                .offset(0);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DirectoryUser> byIds(String organizationId, List<String> userIds) {

        // Total by construction: an id that resolves to no row is an erased member, not an absent result. Callers
        // render what they are given, so a subject that was rewritten to a surrogate can never come back as a blank.
        var ended = endedMemberships.endedIn(organizationId);
        var found = userStore.findByOrganizationIdAndUserIdIn(organizationId, userIds).stream()
                .map(user -> toDirectoryUser(user, ended))
                .collect(Collectors.toMap(DirectoryUser::userId, Function.identity(), (first, second) -> first));
        return userIds.stream().distinct().map(id -> found.getOrDefault(id, erased(id))).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<String> presentOf(String organizationId, Collection<String> userIds) {

        if (userIds.isEmpty()) {
            return Set.of();
        }
        return present(organizationId, userStore.findByOrganizationIdAndUserIdIn(organizationId, List.copyOf(userIds)))
                .map(DirectoryUser::userId).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> presentUserIds(String organizationId) {

        var ended = endedMemberships.endedIn(organizationId);
        return userStore.findPresentUserIds(organizationId).stream().filter(userId -> !ended.contains(userId)).toList();
    }

    /** {@code IN ()} is not valid SQL, so the guard is correctness rather than a saved round trip. */
    @Override
    @Transactional(readOnly = true)
    public Set<String> awaitingFirstSignIn(String organizationId, Collection<String> userIds) {

        if (userIds.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(userStore.findAwaitingFirstSignIn(organizationId, userIds));
    }

    private static DirectoryUser erased(String userId) {

        return new DirectoryUser(userId, DirectoryUser.DELETED_MEMBER_LABEL, null, null, null, MemberStatus.ERASED);
    }

    private List<DirectoryUser> toDirectoryUsers(UserSearch search) {

        var ended = endedMemberships.endedIn(search.organizationId());
        return userStore.search(search.toBuilder().ended(ended).build()).stream()
                .map(user -> toDirectoryUser(user, ended)).toList();
    }

    private Stream<DirectoryUser> present(String organizationId, List<UserAccount> accounts) {

        var ended = endedMemberships.endedIn(organizationId);
        return accounts.stream().map(account -> toDirectoryUser(account, ended))
                .filter(user -> user.status() == MemberStatus.PRESENT);
    }

    /**
     * {@code lastActiveAt} reads {@code lastSeenAt}, never {@code updatedAt}: SCIM pushes and avatar syncs move the
     * latter, so it once reported a person who had never signed in as freshly active. A null here means not recorded,
     * which the console must render as such rather than as "never active".
     */
    static DirectoryUser toDirectoryUser(UserAccount entity, Set<String> ended) {

        return new DirectoryUser(entity.userId(), entity.displayName(), entity.email(), entity.createdAt(),
                entity.lastSeenAt(), UserDirectory.statusOf(entity.userId(), entity.active(), ended));
    }
}
