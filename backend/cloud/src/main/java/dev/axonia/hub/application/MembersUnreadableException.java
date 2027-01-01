package dev.axonia.hub.application;

/** The identity provider could not say who belongs to the community, so nothing has changed. */
public class MembersUnreadableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public MembersUnreadableException(Throwable cause) {
        super("Sign-in does not answer, so nothing has changed. Try again in a moment.", cause);
    }
}
