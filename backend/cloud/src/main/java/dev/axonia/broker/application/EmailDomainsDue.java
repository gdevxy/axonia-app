package dev.axonia.broker.application;

/** Some of an Organization's email domains are due at the identity provider once this is committed. */
public record EmailDomainsDue(String organizationId) {
}
