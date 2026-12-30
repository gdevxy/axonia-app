package dev.axonia.broker.application.port.out;

import java.util.List;

/**
 * Outbound port for reading a DNS name's TXT records.
 *
 * <p>
 * Exists so that domain-ownership verification is a domain rule rather than a resolver call: the name being looked up
 * is composed from a domain a tenant typed, so every implementation must bound how long a lookup can take and must
 * answer an unresolvable name with an empty list rather than an exception. A verification attempt that could hang
 * indefinitely would let a tenant park a request thread by claiming a domain whose nameserver never answers.
 */
public interface TxtRecords {

    /**
     * The TXT record values published at {@code name}, or an empty list when the name does not resolve, publishes no
     * TXT record, or cannot be reached within the implementation's timeout. Never null.
     */
    List<String> txtRecordsOf(String name);
}
