package dev.axonia.departure.domain;

/** Why somebody is out of an Organization. Only {@link #REMOVED} keeps them from joining again. */
public enum DepartureReason {
    REMOVED, LEFT
}
