package dev.axonia.access.application;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.FormerOwner;
import dev.axonia.access.api.OwnerStandDown;
import dev.axonia.access.api.spi.OwnershipAnchorPolicy;
import dev.axonia.access.application.port.out.RoleBindingStore;
import dev.axonia.access.application.port.out.RoleStore;
import dev.axonia.access.domain.RoleDefinition;
import dev.axonia.access.domain.SubjectBinding;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.api.UserDirectory.DirectoryUser;
import dev.axonia.identity.api.UserDirectory.MemberStatus;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.policy.PolicyOpinions;
import lombok.RequiredArgsConstructor;

/**
 * Who owns an Organization, by this codebase's one definition of "owns".
 *
 * <p>
 * Ownership is held by a <em>direct</em> {@code USER} binding to the seeded "Owner" role and by nothing else. A
 * {@code GROUP} binding to that role never counts: a group is a set of people the directory asserts at sign-in, and an
 * Organization whose only Owner binding names a group can be left with nobody able to sign in as its Owner the moment
 * the directory stops asserting it.
 *
 * <p>
 * Extracted from {@code RoleBindingService} so that the deletion guards and the account-erasure orchestrator's
 * last-Owner check answer the ownership question from one place. The community repair hatch asks a different question,
 * whether the caller holds the Owner role through any binding, and reads only {@link #ownerRoleId} from here. Ungated
 * on purpose, exactly as {@code AccessSeeder} is: the erasure caller acts across an arbitrary Organization with no HTTP
 * request and no permission of its own.
 */
@Component
@RequiredArgsConstructor
public class OrganizationOwnership implements OwnerStandDown {

    private static final String USER = "USER";
    private static final String OWNER_ROLE = "Owner";

    private final RoleStore roleStore;
    private final RoleBindingStore bindingStore;
    private final List<OwnershipAnchorPolicy> anchors;
    private final OrganizationRegistry organizations;
    private final UserDirectory directory;

    /**
     * Whether {@code subject} is a <em>direct USER</em> Owner beside no other who can act, ignoring GROUP Owner
     * bindings entirely. An Owner who is switched off cannot act, so they are no other Owner. A GROUP Owner binding
     * sitting alongside a lone USER one does not hide this: {@link #heldBy} already never counts a GROUP binding as an
     * Owner, so a revoke leaving zero USER Owner bindings leaves the Organization with no Owner by the definition
     * above, whatever GROUP bindings remain.
     */
    private boolean isSoleUserOwner(String organizationId, String subject) {

        var owners = ownersOf(organizationId);
        return owners.contains(subject)
                && noneCanAct(organizationId, owners.stream().filter(owner -> !owner.equals(subject)).toList());
    }

    @Transactional(readOnly = true)
    public List<String> ownersOf(String organizationId) {

        return ownerBindings(organizationId).stream().filter(b -> USER.equals(b.subjectType()))
                .map(SubjectBinding::subjectId).toList();
    }

    /** Somebody without a profile counts as able to act: they have only not visited yet. */
    private boolean noneCanAct(String organizationId, List<String> owners) {

        return owners.isEmpty() || directory.byIds(organizationId, owners).stream()
                .filter(owner -> owner.status() == MemberStatus.DEACTIVATED).map(DirectoryUser::userId).toList()
                .containsAll(owners);
    }

    /** Whether {@code subject} going would leave an Organization without an Owner it cannot get back. */
    @Transactional(readOnly = true)
    public boolean isLastOwner(String organizationId, String subject) {

        return !isAnchoredOutsideTheProduct(organizationId) && isSoleUserOwner(organizationId, subject);
    }

    /** Locks first and reads afterwards, so the answer still holds when the caller's transaction commits. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireAnotherOwner(String organizationId, String subject) {

        organizations.lockMembership(organizationId);
        if (isLastOwner(organizationId, subject)) {
            throw lastOwner();
        }
    }

    /** An Organization the registry does not hold has no Owner to lose, whatever the identity provider still lists. */
    @Override
    @Transactional
    public Optional<FormerOwner> standDown(String organizationId, String subject) {

        if (!organizations.organizationExists(organizationId)) {
            return Optional.empty();
        }
        organizations.lockMembership(organizationId);
        if (isLastOwner(organizationId, subject)) {
            throw lastOwner();
        }
        var held = ownerBindings(organizationId).stream().filter(binding -> heldBy(binding, subject)).findFirst();
        held.ifPresent(bindingStore::delete);
        return held.map(binding -> new FormerOwner(organizationId, subject, binding.subjectLabel()));
    }

    @Override
    @Transactional
    public void reinstate(FormerOwner owner) {

        organizations.lockMembership(owner.organizationId());
        ownerRoleId(owner.organizationId())
                .filter(role -> !bindingStore.exists(owner.organizationId(), USER, owner.subject(), role))
                .ifPresent(role -> bindingStore
                        .save(SubjectBinding.builder().organizationId(owner.organizationId()).subjectType(USER)
                                .subjectId(owner.subject()).subjectLabel(owner.label()).roleId(role).build()));
    }

    private static ConflictException lastOwner() {

        return new ConflictException("last_owner",
                "At least one person must keep the Owner role. Grant it to somebody else first.");
    }

    /**
     * Whether the Organization's ownership is anchored outside the product ({@link OwnershipAnchorPolicy}), so that no
     * binding removed inside it can leave the Organization without an Owner. No, unless a contributor says so.
     */
    private boolean isAnchoredOutsideTheProduct(String organizationId) {

        return PolicyOpinions.sole(anchors, anchor -> anchor.anchoredOutsideTheProduct(organizationId)).orElse(false);
    }

    /** Whether {@code binding} is a binding to this Organization's seeded Owner role, not to some other role. */
    @Transactional(readOnly = true)
    public boolean isOwnerRoleBinding(SubjectBinding binding) {

        return ownerRoleId(binding.organizationId()).filter(binding.roleId()::equals).isPresent();
    }

    private List<SubjectBinding> ownerBindings(String organizationId) {

        return ownerRoleId(organizationId).map(bindingStore::boundTo).orElse(List.of());
    }

    /** The id of this Organization's seeded Owner role, empty only when the founding invariant is broken. */
    @Transactional(readOnly = true)
    public Optional<Long> ownerRoleId(String organizationId) {

        return roleStore.findByName(organizationId, OWNER_ROLE).map(RoleDefinition::id);
    }

    private boolean heldBy(SubjectBinding binding, String subject) {

        return USER.equals(binding.subjectType()) && binding.subjectId().equals(subject);
    }
}
