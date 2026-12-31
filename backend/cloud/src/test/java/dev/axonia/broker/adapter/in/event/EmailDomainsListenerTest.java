package dev.axonia.broker.adapter.in.event;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.EmailDomainRelease;
import dev.axonia.broker.application.EmailDomainsDue;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EmailDomainsListenerTest {

    private final EmailDomainRelease release = mock(EmailDomainRelease.class);
    private final EmailDomainsListener sut = new EmailDomainsListener(release);

    @Test
    void whatIsDueIsSettledAndAFailureStaysWithTheSweep() {

        doThrow(new IllegalStateException("down")).when(release).settle("acme");

        assertThatCode(() -> sut.on(new EmailDomainsDue("acme"))).doesNotThrowAnyException();

        verify(release).settle("acme");
    }
}
