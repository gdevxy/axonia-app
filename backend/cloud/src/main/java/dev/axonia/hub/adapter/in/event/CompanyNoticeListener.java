package dev.axonia.hub.adapter.in.event;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import dev.axonia.departure.api.MembershipEnded;
import dev.axonia.hub.application.CompanyNotices;
import lombok.RequiredArgsConstructor;

/** Whoever is out has nothing left to be told, in the transaction that ends their membership. */
@Component
@RequiredArgsConstructor
class CompanyNoticeListener {

    private final CompanyNotices notices;

    @EventListener
    void on(MembershipEnded event) {
        notices.withdraw(event.organizationId(), event.subject());
    }
}
