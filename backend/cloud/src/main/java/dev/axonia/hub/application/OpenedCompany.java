package dev.axonia.hub.application;

/** A company somebody has just opened, with the address of its first community. */
public record OpenedCompany(String id, String name, String communitySlug) {
}
