package dev.axonia.broker.adapter.in.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import dev.axonia.broker.application.EmailDomainRelease;
import dev.axonia.broker.application.EmailDomainsDue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Settles an Organization's email domains at once; {@code EmailDomainReleaseSweep} repeats what fails here. */
@Slf4j
@Component
@RequiredArgsConstructor
class EmailDomainsListener {

    private final EmailDomainRelease release;

    @TransactionalEventListener
    void on(EmailDomainsDue event) {

        try {
            release.settle(event.organizationId());
        } catch (RuntimeException e) {
            log.warn("Settling the email domains of organization {} failed, and the next sweep repeats it: {}",
                    event.organizationId(), e.getClass().getSimpleName());
        }
    }
}
