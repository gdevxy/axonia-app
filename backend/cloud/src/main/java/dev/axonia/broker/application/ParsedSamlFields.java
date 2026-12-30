package dev.axonia.broker.application;

import java.util.List;

/**
 * Result of parsing a SAML IdP metadata document - the fields required to provision a SAML SSO connection. Returned by
 * {@code POST /sso/connections/parse-metadata} so the frontend can pre-fill the create form.
 */
public record ParsedSamlFields(String entityId, String ssoUrl, List<String> signingCertificates) {
}
