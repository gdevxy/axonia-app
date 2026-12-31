package dev.axonia.departure.domain;

/**
 * Why somebody is out of an Organization. {@link #REMOVED} keeps them from joining again until an Owner lets them, and
 * {@link #DIRECTORY} until the directory that switched them off switches them on.
 */
public enum DepartureReason {
    REMOVED, LEFT, DIRECTORY
}
