package dev.axonia.broker.adapter.out.identity;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BrokeredSubjectsTest {

    @Test
    void noDirectoryKeyIsASubject() {

        // when
        var actual = new BrokeredSubjects().subjectOf("3f2b8c1e-7d4a-4e9b-a6c2-1d5e8f0b9a73");

        // then
        assertThat(actual).isEmpty();
    }
}
