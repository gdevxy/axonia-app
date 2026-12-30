/**
 * The identity broker: Keycloak Organizations and users, federated sign-in connections, email domain proofs, platform
 * accounts and signed-in sessions. It implements identity's ports for the Cloud edition; the Self-hosted edition trusts
 * one issuer directly and has no broker (ADR-0051).
 */
@org.springframework.modulith.ApplicationModule(displayName = "Identity broker")
package dev.axonia.broker;
