package dev.axonia.departure.domain;

public enum MembershipState {

    PRESENT, REMOVED, LEFT, SWITCHED_OFF;

    public static MembershipState after(DepartureReason reason) {

        return switch (reason) {
            case REMOVED -> REMOVED;
            case LEFT -> LEFT;
            case DIRECTORY -> SWITCHED_OFF;
        };
    }
}
