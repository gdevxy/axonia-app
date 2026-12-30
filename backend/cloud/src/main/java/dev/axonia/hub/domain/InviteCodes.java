package dev.axonia.hub.domain;

import java.security.SecureRandom;

import lombok.experimental.UtilityClass;

/** Crypto-random 11-char base62 invite codes: about 64 bits, shareable and practically unguessable. */
@UtilityClass
public class InviteCodes {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final int LENGTH = 11;
    private static final SecureRandom RANDOM = new SecureRandom();

    public String next() {
        var code = new StringBuilder(LENGTH);
        for (var i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
