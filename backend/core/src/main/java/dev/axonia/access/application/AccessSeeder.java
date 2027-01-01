package dev.axonia.access.application;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.AccessSeeding;
import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.access.api.FoundingRoles;
import dev.axonia.access.api.OwnerBinding;
import dev.axonia.access.api.Permission;
import dev.axonia.access.application.port.out.RoleBindingStore;
import dev.axonia.access.application.port.out.RoleStore;
import dev.axonia.access.domain.RoleDefinition;
import dev.axonia.access.domain.SubjectBinding;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

/**
 * System-initiated access seeding for newly founded Organizations and their joiners. Unlike {@link RoleBindingService},
 * methods here are NOT gated by {@link AuthorizationGate}: a freshly provisioned organization has no bindings yet, and
 * the caller (the module founding it) has already decided the outcome. Every method here must execute inside a
 * transaction whose RLS scope is {@code organizationId} (see {@code dev.axonia.shared.api.tenancy.OrganizationScope});
 * none of them read the security context.
 */
@Service
@RequiredArgsConstructor
public class AccessSeeder implements AccessSeeding {

    private static final String OWNER_ROLE_NAME = "Owner";
    private static final String MEMBER_ROLE_NAME = "Member";

    private final RoleStore roleStore;
    private final RoleBindingStore bindingStore;
    private final ApplicablePermissions applicablePermissions;

    /**
     * Seed a fresh enterprise Organization's role catalogue and bind its Owner. A {@code GROUP} owner works only where
     * the identity provider is configured before the first start, as the Self-hosted edition's is: elsewhere nobody can
     * sign in through a directory that is not federated yet, and federating it takes a permission only an Owner holds.
     */
    @Override
    @Transactional
    public void seedEnterpriseAccess(String organizationId, OwnerBinding owner) {
        seedAccess(organizationId, FoundingRoles.ofAnOrganization(owner));
    }

    /** What an Owner was granted beside the catalogue stays: a permission is only ever added here. */
    @Override
    @Transactional
    public void completeEnterpriseAccess(String organizationId) {
        var owner = systemRole(organizationId, OWNER_ROLE_NAME);
        roleStore.save(owner.toBuilder().description(FoundingRoles.OWNER_OF_AN_ORGANIZATION).permissions(Stream
                .concat(owner.permissions().stream(), permissionsFor(organizationId).stream()).distinct().toList())
                .build());
        roleStore.save(systemRole(organizationId, MEMBER_ROLE_NAME).toBuilder()
                .description(FoundingRoles.MEMBER_OF_AN_ORGANIZATION).build());
    }

    /**
     * Seed a fresh Organization's two system roles as {@code roles} describes them, and bind its Owner. The Owner role
     * carries every permission that applies in the Organization, so its registry row must already exist.
     */
    @Override
    @Transactional
    public void seedAccess(String organizationId, FoundingRoles roles) {
        var ownerRole = roleStore.save(RoleDefinition.builder().organizationId(organizationId).name(OWNER_ROLE_NAME)
                .description(roles.ownerDescription()).system(true).slug("owner")
                .permissions(permissionsFor(organizationId)).build());
        roleStore.save(RoleDefinition.builder().organizationId(organizationId).name(MEMBER_ROLE_NAME)
                .description(roles.memberDescription()).system(true).slug("member").permissions(List.of()).build());
        var owner = roles.owner();
        bindingStore.save(SubjectBinding.builder().organizationId(organizationId).subjectType(owner.subjectType())
                .subjectId(owner.subjectId()).subjectLabel(owner.label()).roleId(ownerRole.id()).build());
    }

    /**
     * Bind {@code group} to the Organization's Owner role unless it already is, leaving every other binding as it is.
     * The Self-hosted edition calls it at each start, so a newly configured owner group gains the role while the
     * previous one keeps it until an Owner removes it. Returns whether a binding was added.
     */
    @Override
    @Transactional
    public boolean ensureGroupOwner(String organizationId, OwnerBinding.Group group) {
        var owner = systemRole(organizationId, OWNER_ROLE_NAME);
        if (bindingStore.exists(organizationId, group.subjectType(), group.subjectId(), owner.id())) {
            return false;
        }
        bindingStore.save(SubjectBinding.builder().organizationId(organizationId).subjectType(group.subjectType())
                .subjectId(group.subjectId()).subjectLabel(group.label()).roleId(owner.id()).build());
        return true;
    }

    /**
     * Bind a joiner to the hub's Member role. Returns {@code false} (no write) when the subject already holds any USER
     * binding in the org: membership is idempotent, a binding IS the membership.
     */
    @Override
    @Transactional
    public boolean bindMemberIfAbsent(String organizationId, String subject, String subjectLabel) {
        var alreadyBound = bindingStore.listIn(organizationId).stream()
                .anyMatch(b -> "USER".equals(b.subjectType()) && subject.equals(b.subjectId()));
        if (alreadyBound) {
            return false;
        }
        var member = systemRole(organizationId, MEMBER_ROLE_NAME);
        bindingStore.save(SubjectBinding.builder().organizationId(organizationId).subjectType("USER").subjectId(subject)
                .subjectLabel(subjectLabel).roleId(member.id()).build());
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> labelOf(String organizationId, String subject) {
        return bindingStore.findBySubject(organizationId, "USER", subject).stream().map(SubjectBinding::subjectLabel)
                .filter(Objects::nonNull).findFirst();
    }

    /**
     * Remove every USER binding the subject holds in the org (the inverse of {@link #bindMemberIfAbsent}), for a hub
     * departure. All of the subject's roles go at once: leaving the hub is leaving, not demotion. Returns {@code false}
     * (no write) when the subject holds none: no binding IS no membership.
     */
    @Override
    @Transactional
    public boolean unbindUser(String organizationId, String subject) {
        var bindings = bindingStore.listIn(organizationId).stream()
                .filter(b -> "USER".equals(b.subjectType()) && subject.equals(b.subjectId())).toList();
        bindings.forEach(bindingStore::delete);
        return !bindings.isEmpty();
    }

    private RoleDefinition systemRole(String organizationId, String name) {
        return roleStore.findByName(organizationId, name)
                .orElseThrow(() -> new NotFoundException(name + " role missing for organization: " + organizationId));
    }

    private List<String> permissionsFor(String organizationId) {
        return applicablePermissions.in(organizationId).stream().map(Permission::code).toList();
    }
}
