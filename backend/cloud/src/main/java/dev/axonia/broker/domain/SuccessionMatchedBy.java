package dev.axonia.broker.domain;

/** What a succession matched a member on. */
public enum SuccessionMatchedBy {

    /** The arriving address was already the address the member held. */
    EXACT_ADDRESS,

    /** The arriving address became the member's after the declared domain rewrite. */
    REWRITTEN_ADDRESS
}
