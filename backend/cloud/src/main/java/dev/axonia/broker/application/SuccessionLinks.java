package dev.axonia.broker.application;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.SuccessionLinkStore;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SuccessionLinkRecord;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

/**
 * The record of who a succession matched, and the undoing of one match.
 *
 * <p>
 * Apart from {@link SuccessionService} because the two are about different things with different lifetimes. That one
 * owns the <em>window</em>: what a customer declared, what reaches Keycloak, and the refusals that keep the declaration
 * from being an account-takeover primitive. This owns what the window produced, which outlives it - closing a
 * succession deliberately leaves these rows where they are, so an administrator can still see who was moved and reverse
 * any one of them long after the matching stopped.
 *
 * <p>
 * It takes a resolved {@link SsoConnectionRecord} rather than an Organization and an id, for the reason
 * {@link SuccessionService#refuseIfPredecessorLosesADomain} does: the Organization is then the one on the row the
 * caller already read under its own scope, and no caller can reach another customer's matches by naming an Organization
 * the connection does not belong to. The permission gate is the caller's too - this class is reached only through
 * {@link SuccessionService}, which holds it.
 */
@Component
@RequiredArgsConstructor
class SuccessionLinks {

    private final SuccessionLinkStore repository;
    private final ConnectionRouting routing;
    private final MemberIdentityLinks memberIdentityLinks;
    private final UserDirectory directory;

    /** One page of who this succession recognised, most recent match first. */
    @Transactional(readOnly = true)
    Page<SuccessionLinkView> of(SsoConnectionRecord connection, String query, int page, int size) {

        var organizationId = connection.getOrganizationId();
        var like = "%" + Objects.requireNonNullElse(query, "").strip() + "%";
        var total = repository.countMatching(organizationId, connection.getId(), like);
        // long arithmetic: page and size are both caller-supplied ints, and their product must not silently wrap
        // before it reaches the OFFSET clause.
        var offset = (long) page * size;
        var rows = repository.search(SuccessionLinkSearch.builder().organizationId(organizationId)
                .connectionId(connection.getId()).likeQuery(like).limit(size).offset(offset).build());
        return new PageImpl<>(withMembers(organizationId, rows), PageRequest.of(page, size), total);
    }

    /**
     * One read for the whole page rather than one per row. A subject nothing resolves is left unnamed, never dropped.
     *
     * <p>
     * No merge function on the {@code toMap} below: {@code uq_sso_succession_link} is unique on
     * {@code (organization_id, sso_connection_id, user_id)}, and {@code rows} is already scoped to one connection, so
     * two rows sharing a {@code userId} here is impossible, not merely unseen - {@code directory.byIds} is asked about
     * ids that are already distinct. A merge function that silently kept the first of two would be dead code standing
     * in for an invariant the schema already holds; if that invariant were ever wrong, the two-argument {@code toMap}
     * throws rather than hiding it.
     */
    private List<SuccessionLinkView> withMembers(String organizationId, List<SuccessionLinkRecord> rows) {

        if (rows.isEmpty()) {
            return List.of();
        }
        var bySubject = directory.byIds(organizationId, rows.stream().map(SuccessionLinkRecord::getUserId).toList())
                .stream().collect(Collectors.toMap(UserDirectory.DirectoryUser::userId, member -> member));
        return rows.stream().map(row -> SuccessionLinkView.of(row, bySubject.get(row.getUserId()))).toList();
    }

    /**
     * Takes one member's arrival back off the account it was joined to, and forgets that it was.
     *
     * <p>
     * It deletes the federated identity the succession created and nothing else. The account is untouched, and it stays
     * reachable through the predecessor connection, which is still live while the window is open - so the member the
     * match was wrong about has lost nothing, and the person who was wrongly linked signs in as themselves next time.
     *
     * <p>
     * <strong>The limit, plainly: the identity link is reversible, the actions taken under it are not.</strong>
     * Somebody who posted, joined a community or answered a question while wrongly linked did all of that on the other
     * person's account, and this leaves every one of those contributions exactly where it is. That is an argument for
     * clause 2 being as narrow as it is - a succession reaches only the accounts the predecessor connection already
     * authenticated - and not an argument for making this reversal cleverer.
     *
     * <p>
     * Every one of the connection's aliases is unlinked rather than the one the member arrived through, because the row
     * does not record which that was and a connection holds one identity provider per routable domain. A member matched
     * by a succession holds exactly one link on the connection, so this removes that one; an alias they are not linked
     * on is a no-op at the broker. The set is {@link ConnectionRouting#everyAliasOf}'s to state and nothing else's - it
     * is the same set {@link SuccessionRecorder} read the evidence out of, and an alias missing from one and present in
     * the other is a member left linked with no record of it.
     *
     * <p>
     * <strong>The broker call comes before the delete on purpose.</strong> The row is the only thing that names this
     * member as somebody a succession matched, so it is what a second attempt is found through. Unlink first and every
     * way this can fail leaves the row standing: the next undo repeats an unlink that is a no-op on an alias already
     * cleared, and finishes. Delete first and the same failure has to be caught by a rollback to avoid committing a
     * forgotten member who is still linked - which holds today, and stops holding the moment somebody moves the delete
     * into a transaction of its own, or {@link MemberIdentityLinks#unlink} starts swallowing what it cannot do. This
     * order needs no such assumption.
     */
    @Transactional
    void undo(SsoConnectionRecord connection, String userId) {

        var link = repository
                .findByOrganizationIdAndSsoConnectionIdAndUserId(connection.getOrganizationId(), connection.getId(),
                        userId)
                .orElseThrow(() -> new NotFoundException(
                        "no succession match is recorded for " + userId + " on connection " + connection.getId()));
        for (var alias : routing.everyAliasOf(connection)) {
            memberIdentityLinks.unlink(userId, alias);
        }
        repository.delete(link);
    }
}
