package dev.axonia.support.domain;

import java.util.HashSet;
import java.util.Random;
import java.util.random.RandomGenerator;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReportReferenceTest {

    /** Matches only the alphabet mint() actually draws from: digits 2-9, and the letters minus I, L, O and U. */
    private static final String REFERENCE_FORMAT = "AX-[2-9A-HJKM-NP-TV-Z]{6}";

    @Test
    void mintsAPrefixedSixCharacterCode() {

        var reference = ReportReference.mint(RandomGenerator.getDefault());

        assertThat(reference.value()).matches(REFERENCE_FORMAT);
    }

    /**
     * The alphabet excludes the four pairs a person reads wrong off a phone screen. A code containing one of them could
     * only have come from somewhere other than mint(), so the constructor rejects it rather than trusting the caller.
     */
    @Test
    void rejectsTheAmbiguousCharacters() {

        assertThatThrownBy(() -> ReportReference.of("AX-0OIL12")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("AX-0OIL12");
    }

    @Test
    void rejectsTheRightLengthWithTheWrongPrefix() {

        assertThatThrownBy(() -> ReportReference.of("BX-7FK3Q2")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BX-7FK3Q2");
    }

    @Test
    void rejectsTheRightPrefixWithTooFewCharacters() {

        assertThatThrownBy(() -> ReportReference.of("AX-7FK3")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("AX-7FK3");
    }

    @Test
    void rejectsTheRightPrefixWithTooManyCharacters() {

        assertThatThrownBy(() -> ReportReference.of("AX-7FK3Q2XX")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("AX-7FK3Q2XX");
    }

    @Test
    void rejectsANullValue() {

        assertThatThrownBy(() -> ReportReference.of(null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("null");
    }

    @Test
    void isCaseInsensitiveSoAQuotedCodeMatchesHoweverItWasTyped() {

        assertThat(ReportReference.of("ax-7fk3q2").value()).isEqualTo("AX-7FK3Q2");
    }

    /**
     * Not a uniqueness proof - the unique constraint on the column is that - but a floor under the generator. A mint()
     * that ignored its RandomGenerator would collide immediately here. The format assertion rides along so the pin on
     * the alphabet is checked across a thousand samples rather than the single one above.
     *
     * <p>
     * The generator is seeded on purpose. Drawing 6 characters from a 30-character alphabet gives 30^6 = 729,000,000
     * possible values, so 1000 draws from an unseeded generator collide with probability roughly
     * 1000*999/(2*729000000), about 0.069%, once in every 1460 runs. That is rare enough to pass a green gate for weeks
     * and then fail it for no code reason. A fixed seed makes this test produce the same 1000 values on every run
     * forever - do not restore RandomGenerator.getDefault() here, it reintroduces the flake.
     */
    @Test
    void doesNotRepeatItselfAcrossAThousandMints() {

        var random = new Random(42L);
        var seen = new HashSet<String>();

        for (var i = 0; i < 1000; i++) {
            var value = ReportReference.mint(random).value();
            assertThat(value).matches(REFERENCE_FORMAT);
            seen.add(value);
        }

        assertThat(seen).hasSize(1000);
    }
}
