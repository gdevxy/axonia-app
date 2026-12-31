package dev.axonia.broker.domain;

import java.util.Arrays;
import java.util.Optional;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The realm's own social sign-ins, which belong to a person and never to a company. */
@Getter
@RequiredArgsConstructor
public enum SocialLogin {

    GOOGLE("google", "Google"), GITHUB("github", "GitHub");

    private final String alias;
    private final String label;

    public static Optional<SocialLogin> ofAlias(String alias) {

        return Arrays.stream(values()).filter(login -> login.alias.equalsIgnoreCase(alias)).findFirst();
    }
}
