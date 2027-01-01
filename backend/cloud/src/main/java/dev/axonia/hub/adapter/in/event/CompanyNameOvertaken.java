package dev.axonia.hub.adapter.in.event;

/**
 * A community's new name reached the identity provider although its Organization had become a company meanwhile.
 * {@code companyName} is the one it has to have.
 */
record CompanyNameOvertaken(String organizationId, String companyName) {
}
