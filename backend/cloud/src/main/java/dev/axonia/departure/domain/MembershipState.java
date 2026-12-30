package dev.axonia.departure.domain;

public enum MembershipState {

    PRESENT, REMOVED, LEFT;

    public static MembershipState after(DepartureReason reason) {

        return switch (reason) {
            case REMOVED -> REMOVED;
            case LEFT -> LEFT;
        };
    }
}
