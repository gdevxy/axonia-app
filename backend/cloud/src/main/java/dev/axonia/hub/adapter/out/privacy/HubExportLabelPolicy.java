package dev.axonia.hub.adapter.out.privacy;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.privacy.api.spi.ExportLabelPolicy;
import lombok.RequiredArgsConstructor;

/**
 * A hub's export packages are labelled with its public address where it has one: the name its members already know it
 * by from its link, so two archives from two hubs are told apart at a glance.
 */
@Component
@RequiredArgsConstructor
class HubExportLabelPolicy implements ExportLabelPolicy {

    private final HubCards hubCards;

    @Override
    @Transactional(readOnly = true)
    public Optional<String> label(String organizationId) {

        return hubCards.card(organizationId).map(HubCard::publicAddress);
    }
}
