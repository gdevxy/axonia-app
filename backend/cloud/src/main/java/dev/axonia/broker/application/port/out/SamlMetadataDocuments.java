package dev.axonia.broker.application.port.out;

import java.util.Optional;

import dev.axonia.broker.application.SamlMetadataParser.SamlIdpMetadata;

/** Where a SAML identity provider publishes its metadata, asked at a descriptor URL. */
public interface SamlMetadataDocuments {

    /** The metadata at {@code url}, or empty when it is absent, not fetchable, or nothing usable answered. */
    Optional<SamlIdpMetadata> fetch(String url);

    /** The document itself, but only when it really is usable SAML metadata. */
    Optional<String> fetchUsableDocument(String url);
}
