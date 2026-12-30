package dev.axonia.support.domain;

import java.util.random.RandomGenerator;

/**
 * The code a reporter is given at submit and can quote in a later mail. Short enough to read off a phone, type into a
 * mail, and say out loud.
 *
 * <p>
 * Random rather than sequential, deliberately: a sequential code tells any customer how many reports axonia has ever
 * received. Uniqueness is enforced by the unique constraint on {@code support_report_receipt.reference} rather than by
 * a read-before-insert, so two concurrent submits cannot both believe they won.
 *
 * <p>
 * The alphabet drops {@code 0/O} and {@code 1/I/L}, the pairs a person misreads and then mistypes. Matching is
 * case-insensitive because the code will be quoted however the quoter's mail client felt like capitalising it.
 */
public record ReportReference(String value) {

    private static final String PREFIX = "AX-";
    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final int LENGTH = 6;

    public ReportReference {
        value = normalise(value);
    }

    public static ReportReference mint(RandomGenerator random) {

        var code = new StringBuilder(PREFIX);
        for (var i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return new ReportReference(code.toString());
    }

    public static ReportReference of(String value) {

        return new ReportReference(value);
    }

    private static String normalise(String value) {

        var upper = value == null ? "" : value.trim().toUpperCase(java.util.Locale.ROOT);
        if (!upper.startsWith(PREFIX) || upper.length() != PREFIX.length() + LENGTH) {
            throw new IllegalArgumentException("Not a report reference: '" + value + "'");
        }
        var code = upper.substring(PREFIX.length());
        if (code.chars().anyMatch(character -> ALPHABET.indexOf(character) < 0)) {
            throw new IllegalArgumentException("Not a report reference: '" + value + "'");
        }
        return upper;
    }
}
