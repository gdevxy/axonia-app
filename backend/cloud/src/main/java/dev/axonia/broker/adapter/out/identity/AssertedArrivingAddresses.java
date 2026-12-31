package dev.axonia.broker.adapter.out.identity;

import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.broker.application.AssertedAddresses;
import dev.axonia.identity.api.spi.ArrivingAddresses;
import lombok.RequiredArgsConstructor;

/** An Organization vouches for the addresses its own connections asserted. */
@Component
@RequiredArgsConstructor
class AssertedArrivingAddresses implements ArrivingAddresses {

    private final AssertedAddresses assertedAddresses;

    @Override
    public List<String> of(String organizationId, String subject) {

        return assertedAddresses.of(organizationId, subject);
    }
}
