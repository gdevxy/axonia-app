package dev.axonia.broker.domain;

import java.time.Instant;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

@Getter
@Builder(toBuilder = true)
@ToString
public class SsoConnectionDomainRecord {

    private Long id;

    private Long ssoConnectionId;
    private String organizationId;
    private String domain;
    private String keycloakIdpAlias;

    /**
     * What the last brokered sign-in test through THIS route's alias said; null until one has run. Written only for a
     * derived alias, by {@code SsoConnectionDomainStore#stampRouteTestResult} - a row carrying the connection's base
     * alias is never stamped here, because its proof is the connection's own {@code lastTest*} columns and
     * {@code ConnectionRouting#routesOf} reads it from there.
     */
    private String lastTestOutcome; // ConnectionTestOutcome name

    /**
     * A bounded {@link ConnectionTestFailure} name and nothing else, for the reason {@code SsoConnectionRecord} states
     * about its own copy of these three; null on a pass.
     */
    private String lastTestDetail; // ConnectionTestFailure name

    /** When the last brokered sign-in test through THIS route's alias ran; null until one has. */
    private Instant lastTestAt;

    /**
     * Which of the predecessor connection's domains this domain's addresses came from, or null when the addresses did
     * not change. Only meaningful while the owning connection has an open succession.
     */
    private String succeededDomain;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version;
}
