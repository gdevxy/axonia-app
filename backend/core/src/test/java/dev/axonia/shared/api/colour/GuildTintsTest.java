package dev.axonia.shared.api.colour;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GuildTintsTest {

    @Test
    void aCommunityWithoutAnAccentIsTintedFromTheNeutralGrey() {

        assertThat(GuildTints.of(null)).isEqualTo(
                Map.of("accent", "#786a7e", "blockBackground", "#f6f5f6", "blockBorder", "#e9e7ea", "bandDark",
                        "#312835", "chipBackground", "#f3f2f3", "chipText", "#5d5067", "linkText", "#66586e"));
    }

    @Test
    void aShortHexIsExpandedBeforeItIsMixed() {

        assertThat(GuildTints.of("#abc")).isEqualTo(
                Map.of("accent", "#aabbcc", "blockBackground", "#f9fafb", "blockBorder", "#f1f4f7", "bandDark",
                        "#40414d", "chipBackground", "#f7f9fa", "chipText", "#80889d", "linkText", "#8e99ad"));
    }

    @Test
    void anUppercaseAccentComesOutLowercase() {

        assertThat(GuildTints.of("#DE3B78")).isEqualTo(
                Map.of("accent", "#de3b78", "blockBackground", "#fdf1f6", "blockBorder", "#fae0e9", "bandDark",
                        "#4f1a33", "chipBackground", "#fcedf3", "chipText", "#a52f62", "linkText", "#b8336a"));
    }

    @Test
    void anAccentThatIsNotAHexFallsBackToTheNeutralGrey() {

        assertThat(GuildTints.of("violet")).containsEntry("accent", "#786a7e");
    }
}
