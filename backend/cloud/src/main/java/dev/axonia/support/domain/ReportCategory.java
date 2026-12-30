package dev.axonia.support.domain;

/**
 * What kind of report this is, which is also what decides where it goes. The two categories exist because the
 * destinations do: each is mailed to its own intake address, each with its own downstream automation, so the taxonomy
 * is the routing rather than a label chosen on top of it.
 */
public enum ReportCategory {

    /** Something in the product is broken. Carries a {@link Blocking} level; goes to the incident intake. */
    INCIDENT,

    /** A suggestion for what axonia should do next. Carries no blocking level; goes to the enhancement intake. */
    ENHANCEMENT
}
