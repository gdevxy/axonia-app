package dev.axonia.broker.application;

import java.time.Instant;

/**
 * One Organization's claim on one email domain, and the DNS record that proves it.
 *
 * @param domain
 *            the claimed domain, lower-cased
 * @param recordName
 *            the DNS name the TXT record has to be published at
 * @param recordValue
 *            the exact TXT value that record has to carry; stable for the life of the claim, so an administrator
 *            publishes it once
 * @param verifiedAt
 *            when the record was last seen, or null while the domain is still only claimed. A domain routes nobody
 *            until this is set.
 * @param proofMethod
 *            how ownership was proved: {@code "DNS_TXT"}, {@code "MICROSOFT_DIRECTORY"}, or null while the domain is
 *            still unproved.
 */
public record EmailDomainClaim(String domain, String recordName, String recordValue, Instant verifiedAt,
        String proofMethod) {
}
