package dev.axonia.broker.application;

import java.time.Instant;

import dev.axonia.broker.domain.SuccessionLinkRecord;
import dev.axonia.broker.domain.SuccessionMatchedBy;
import dev.axonia.identity.api.UserDirectory;

/**
 * One member a succession matched, as the console lists them.
 *
 * @param userId
 *            the member's subject, which a match deliberately leaves unchanged: the arrival was joined to the account,
 *            so undoing it has an account to give back
 * @param displayName
 *            the member's name, or null where the subject no longer resolves
 * @param matchedAddress
 *            the address the member held when the succession recognised them, which under a declared rewrite is not the
 *            address they arrived with. {@code SuccessionRecorder} states why that is the half worth keeping
 * @param currentAddress
 *            the address they hold now, which the arrival rewrote, or null where the subject no longer resolves
 * @param matchedBy
 *            whether that address was already theirs or became theirs through the rewrite
 * @param linkedAt
 *            when the match was recorded, which is the first request of the sign-in that made it
 */
public record SuccessionLinkView(String userId, String displayName, String matchedAddress, String currentAddress,
        SuccessionMatchedBy matchedBy, Instant linkedAt) {

    static SuccessionLinkView of(SuccessionLinkRecord row, UserDirectory.DirectoryUser member) {

        var resolved = member.status() != UserDirectory.MemberStatus.ERASED;
        return new SuccessionLinkView(row.getUserId(), resolved ? member.displayName() : null, row.getMatchedAddress(),
                resolved ? member.email() : null, SuccessionMatchedBy.valueOf(row.getMatchedBy()), row.getLinkedAt());
    }
}
