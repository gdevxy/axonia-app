package dev.axonia.identity.application.port.out;

import java.util.List;

/** Every address an Organization vouches for about one subject, asked for at most once per request. */
public interface VouchedAddresses {

    List<String> of(String organizationId, String subject);
}
