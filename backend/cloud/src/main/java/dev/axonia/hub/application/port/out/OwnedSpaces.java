package dev.axonia.hub.application.port.out;

/** The communities and companies one person owns, across every Organization. */
public interface OwnedSpaces {

    long countOf(String subject);

    /** Lets one opening of this person's at a time go on, until the caller's transaction ends. */
    void hold(String subject);
}
