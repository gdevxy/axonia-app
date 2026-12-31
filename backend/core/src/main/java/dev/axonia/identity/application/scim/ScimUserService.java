package dev.axonia.identity.application.scim;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.identity.api.DirectoryDecision;
import dev.axonia.identity.api.MemberDeactivated;
import dev.axonia.identity.application.MemberNames;
import dev.axonia.identity.application.SuccessionAdoption;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.domain.UserAccount;
import dev.axonia.identity.domain.UserArrival;
import dev.axonia.organization.api.OrganizationRegistry;
import lombok.RequiredArgsConstructor;

/**
 * What a directory writes about people. Every write takes the Organization's membership lock before it reads a row, the
 * order every change of who belongs takes them in.
 */
@Service
@RequiredArgsConstructor
public class ScimUserService {

    private static final int DEFAULT_PAGE_SIZE = 100;
    private static final Pattern EQ_FILTER = Pattern.compile("^(\\w+)\\s+eq\\s+\"([^\"]+)\"$",
            Pattern.CASE_INSENSITIVE);

    private final UserStore userStore;
    private final ScimUserMapper mapper;
    private final SuccessionAdoption successions;
    private final DirectorySubjectClaim subjects;
    private final ApplicationEventPublisher events;
    private final MemberNames memberNames;
    private final OrganizationRegistry organizations;

    @Transactional
    public ScimUser create(ScimPrincipal p, ScimUser in) {

        organizations.lockMembership(p.organizationId());
        String externalId = mapper.getExternalId(in);
        String email = mapper.getUserName(in);

        if (externalId != null) {
            userStore.findByOrganizationIdAndExternalId(p.organizationId(), externalId).ifPresent(existing -> {
                throw ScimException.uniquenessConflict("User with externalId already exists: " + externalId);
            });
        }

        // A replacement directory issues fresh externalIds for everybody, so without this a customer who runs SCIM
        // gets a doubled roster before anybody has signed in. Under a succession their administrator declared, the
        // address this push carries is the same person the old directory pushed, so the row is adopted rather than
        // duplicated - which is also what keeps UserService.upsertProfile's second-row consequence from arising at all
        // for these customers.
        //
        // After the externalId conflict rather than before it: a directory re-pushing an id it already provisioned is
        // not migrating anybody, and adopting there would stamp that id onto a second row for
        // uq_identity_user_organization_external to refuse as a 500 instead of the uniqueness conflict a directory can
        // act on. Before the address conflict, because that conflict is exactly what adoption exists to answer
        // differently.
        var adopted = successions.adopt(p.organizationId(),
                SuccessionAdoption.DirectoryPush.builder().externalId(externalId).email(email)
                        .displayName(mapper.getDisplayName(in)).businessUnit(mapper.getBusinessUnit(in))
                        .department(mapper.getDepartment(in)).team(mapper.getTeam(in)).build());
        if (adopted.isPresent()) {
            return mapper.toScim(in.switchedOff() ? switchOff(adopted.get()) : kept(adopted.get(), in));
        }

        if (email != null) {
            userStore.findByOrganizationIdAndEmail(p.organizationId(), email).ifPresent(existing -> {
                throw ScimException.uniquenessConflict("User with userName already exists: " + email);
            });
        }

        String scimId = UUID.randomUUID().toString();

        UserAccount toSave = memberNames.named(UserAccount.builder().organizationId(p.organizationId()).scimId(scimId)
                .externalId(externalId).email(email).active(!in.switchedOff()).arrival(UserArrival.SYNCED)
                .businessUnit(mapper.getBusinessUnit(in)).department(mapper.getDepartment(in)).team(mapper.getTeam(in))
                .build(), mapper.getDisplayName(in));

        UserAccount saved = userStore.save(subjects.withSubject(p.organizationId(), toSave));
        announceDecision(saved);

        return mapper.toScim(saved);
    }

    @Transactional(readOnly = true)
    public ScimUser get(ScimPrincipal p, String scimId) {

        UserAccount entity = userStore.findByOrganizationIdAndScimId(p.organizationId(), scimId)
                .orElseThrow(() -> ScimException.notFound("No SCIM user found: " + scimId));

        return mapper.toScim(entity);
    }

    @Transactional(readOnly = true)
    public ScimListResponse<ScimUser> list(ScimPrincipal p, String filter) {

        List<UserAccount> users;

        if (filter == null || filter.isBlank()) {
            users = userStore.findByOrganizationId(p.organizationId(), DEFAULT_PAGE_SIZE);
        } else {
            users = applyFilter(p.organizationId(), filter);
        }

        List<ScimUser> scimUsers = users.stream().map(mapper::toScim).toList();

        return ScimListResponse.of(scimUsers.size(), 1, scimUsers.size(), scimUsers);
    }

    @Transactional
    public ScimUser replace(ScimPrincipal p, String scimId, ScimUser in) {

        organizations.lockMembership(p.organizationId());
        UserAccount existing = userStore.findByOrganizationIdAndScimId(p.organizationId(), scimId)
                .orElseThrow(() -> ScimException.notFound("No SCIM user found: " + scimId));

        var nowActive = in.active() == null ? existing.active() : in.active();

        UserAccount updated = existing.toBuilder().receivedName(mapper.getDisplayName(in)).email(mapper.getUserName(in))
                .externalId(mapper.getExternalId(in)).active(nowActive).businessUnit(mapper.getBusinessUnit(in))
                .department(mapper.getDepartment(in)).team(mapper.getTeam(in)).build();

        return mapper.toScim(directoryWrite(p, new Change(existing, updated, in.active() != null)));
    }

    @Transactional
    public ScimUser patch(ScimPrincipal p, String scimId, ScimPatchRequest patch) {

        organizations.lockMembership(p.organizationId());
        UserAccount existing = userStore.findByOrganizationIdAndScimId(p.organizationId(), scimId)
                .orElseThrow(() -> ScimException.notFound("No SCIM user found: " + scimId));

        var changes = ScimUserPatch.of(patch);
        return mapper
                .toScim(directoryWrite(p, new Change(existing, changes.appliedTo(existing), changes.statesActive())));
    }

    private record Change(UserAccount before, UserAccount after, boolean statesActive) {
    }

    /** Only a push that says whether somebody is in decides it. */
    private UserAccount directoryWrite(ScimPrincipal p, Change change) {

        var named = memberNames.named(change.after(), change.after().receivedName());
        subjects.requireUnheld(p.organizationId(), named);
        var saved = userStore.save(subjects.withSubject(p.organizationId(), named));
        announceIfDeactivated(change.before(), saved);
        if (change.statesActive()) {
            announceDecision(saved);
        }
        return saved;
    }

    private UserAccount kept(UserAccount adopted, ScimUser in) {

        if (in.active() != null) {
            announceDecision(adopted);
        }
        return adopted;
    }

    private UserAccount switchOff(UserAccount account) {

        var saved = userStore.save(account.toBuilder().active(false).build());
        announceIfDeactivated(account, saved);
        announceDecision(saved);
        return saved;
    }

    private void announceDecision(UserAccount account) {

        if (account.userId() != null) {
            events.publishEvent(new DirectoryDecision(account.organizationId(), account.userId(),
                    !Boolean.FALSE.equals(account.active())));
        }
    }

    private void announceIfDeactivated(UserAccount before, UserAccount after) {

        var wasActive = !Boolean.FALSE.equals(before.active());
        var isInactive = Boolean.FALSE.equals(after.active());
        if (wasActive && isInactive && after.userId() != null) {
            events.publishEvent(new MemberDeactivated(after.organizationId(), after.userId()));
        }
    }

    @Transactional
    public void delete(ScimPrincipal p, String scimId) {

        organizations.lockMembership(p.organizationId());
        UserAccount existing = userStore.findByOrganizationIdAndScimId(p.organizationId(), scimId)
                .orElseThrow(() -> ScimException.notFound("No SCIM user found: " + scimId));

        switchOff(existing);
    }

    // --- private helpers ---

    private List<UserAccount> applyFilter(String organizationId, String filter) {

        Matcher m = EQ_FILTER.matcher(filter.trim());
        if (!m.matches()) {
            return List.of();
        }

        String attr = m.group(1);
        String value = m.group(2);

        if ("userName".equalsIgnoreCase(attr)) {
            return userStore.findByOrganizationIdAndEmail(organizationId, value).map(List::of).orElse(List.of());
        } else if ("externalId".equalsIgnoreCase(attr)) {
            return userStore.findByOrganizationIdAndExternalId(organizationId, value).map(List::of).orElse(List.of());
        }

        return List.of();
    }
}
