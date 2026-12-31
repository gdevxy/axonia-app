package dev.axonia.identity.application;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.axonia.identity.api.MemberPresence.Presence;

import static org.assertj.core.api.Assertions.assertThat;

class MemberAccountsAdapterTest {

    @ParameterizedTest
    @CsvSource({"IN, true", "OUT, false", "UNKNOWN, false"})
    void onlySomebodyKnownWhoIsInIsActive(Presence presence, boolean expected) {

        // when / then
        assertThat(new MemberAccountsAdapter((_, _) -> presence).isActive("northwind", "alice")).isEqualTo(expected);
    }
}
