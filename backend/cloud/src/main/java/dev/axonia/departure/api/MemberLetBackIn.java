package dev.axonia.departure.api;

/** An Owner let somebody back in who was out. Published inside the transaction that ends the departure. */
public record MemberLetBackIn(String organizationId, String subject) {
}
