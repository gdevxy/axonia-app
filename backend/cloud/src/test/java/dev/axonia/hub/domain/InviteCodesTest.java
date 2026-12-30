package dev.axonia.hub.domain;

import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InviteCodesTest {

    @Test
    void next_producesElevenBase62Characters() {
        IntStream.range(0, 50).forEach(i -> assertThat(InviteCodes.next()).matches("[A-Za-z0-9]{11}"));
    }

    @Test
    void next_doesNotRepeatInPractice() {
        var codes = IntStream.range(0, 1000).mapToObj(i -> InviteCodes.next()).distinct().count();
        assertThat(codes).isEqualTo(1000);
    }
}
