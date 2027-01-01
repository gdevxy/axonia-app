package dev.axonia.hub.adapter.in.event;

/**
 * A community's new name reached the identity provider although its Organization had become a company meanwhile.
 */
record CompanyNameOvertaken(String organizationId) {
}
