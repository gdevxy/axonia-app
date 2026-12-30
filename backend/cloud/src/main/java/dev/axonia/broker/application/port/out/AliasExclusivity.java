package dev.axonia.broker.application.port.out;

/** Whether an identity provider alias belongs to one Organization alone, asked across every Organization. */
public interface AliasExclusivity {

    /** Passes when exactly one Organization holds {@code alias}, and throws otherwise. */
    void requireSoleHolder(String alias);
}
