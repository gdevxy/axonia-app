package dev.axonia.support.domain;

/**
 * How much an incident is stopping the person reporting it. The tag travels in the mail subject rather than only the
 * body, so the downstream automation can label from the subject without parsing prose.
 *
 * <p>
 * Named as severities because the reporter picks from a scale they can see rising, not from three sentences they have
 * to compare; the form pairs each name with a sentence about the reporter's own morning so the choice stays one they
 * can actually judge.
 */
public enum Blocking {

    MINOR("minor", "Minor"), MAJOR("major", "Major"), CRITICAL("critical", "Critical");

    private final String tag;
    private final String label;

    Blocking(String tag, String label) {

        this.tag = tag;
        this.label = label;
    }

    /** The lowercase token placed in the mail subject, e.g. {@code [stuck]}. */
    public String tag() {

        return tag;
    }

    /** The wording the reporter chose, repeated in the mail body so the issue reads as they meant it. */
    public String label() {

        return label;
    }
}
