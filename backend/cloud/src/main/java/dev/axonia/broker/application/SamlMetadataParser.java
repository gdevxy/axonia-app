package dev.axonia.broker.application;

import java.io.IOException;
import java.io.StringReader;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import dev.axonia.broker.domain.BadSsoMetadataException;

/**
 * XXE-safe parser for SAML 2.0 IdP metadata XML.
 *
 * <p>
 * Extracts the fields required to provision a SAML connection: {@code entityID}, the SSO URL for the binding the broker
 * actually uses, and every signing certificate the document offers.
 */
public class SamlMetadataParser {

    private static final String NS_METADATA = "urn:oasis:names:tc:SAML:2.0:metadata";
    private static final String NS_DSIG = "http://www.w3.org/2000/09/xmldsig#";
    private static final String BINDING_POST = "urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST";
    private static final String BINDING_REDIRECT = "urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect";

    /** Parsed representation of an IdP metadata document. */
    public record SamlIdpMetadata(String entityId, String ssoUrl, List<String> signingCertificates) {
    }

    /**
     * Parses {@code xml} and returns the extracted metadata.
     *
     * @throws BadSsoMetadataException
     *             if the XML is malformed, contains a DOCTYPE declaration, or is missing any required element.
     */
    public SamlIdpMetadata parse(String xml) {
        Document doc = parseSecurely(xml);
        return new SamlIdpMetadata(extractEntityId(doc), extractSsoUrl(doc), extractCertificates(doc));
    }

    // ── XML parsing ────────────────────────────────────────────────────────────

    /**
     * XXE-safe parse: factory hardening, builder creation, and {@code parse()} are all co-located in this single method
     * so that SpotBugs / Find-Security-Bugs intra-procedural {@code XXE_DOCUMENT} analysis can confirm the hardening
     * before the parse call. Fail-closed: an unsupported security feature throws rather than silently proceeding
     * insecure.
     */
    private Document parseSecurely(String xml) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setNamespaceAware(true);
            var builder = factory.newDocumentBuilder();
            return builder.parse(new InputSource(new StringReader(withoutByteOrderMark(xml))));
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new BadSsoMetadataException("Could not parse SAML metadata XML", e);
        }
    }

    /**
     * Finishes a decode somebody else started, which is the last thing between this parser and the document Microsoft
     * actually serves.
     *
     * <p>
     * The XML spec puts a byte-order mark <em>before</em> the prolog, as a signature of how the bytes are encoded
     * rather than as content. A parser handed the raw bytes reads it as exactly that and never sees it again. This one
     * is handed a {@code String}, whose encoding was settled before it arrived - by {@code SamlMetadataSource}'s
     * {@code new String(bytes, UTF_8)} for a fetched document, and by the HTTP layer for a pasted one - so those three
     * bytes have already become a {@code U+FEFF} character with nothing left to signify, and a {@code StringReader}
     * offers no encoding for it to be a signature of. It is then content, it sits before the prolog, and every Entra
     * federation metadata document opens with one.
     *
     * <p>
     * That is not a small class of documents: it is every SAML connection to Microsoft Entra reached by descriptor URL,
     * which is the vendor the descriptor-URL path was built for. The parse threw, {@code SamlMetadataSource} collapsed
     * the throw to "nothing usable answered" as it collapses every other non-answer, and the console reported
     * {@code Metadata URL verification pending} against an address that was answering correctly - so the connection
     * stayed pinned to the static certificate parsed out of a pasted document and never graduated to the self-renewing
     * one the whole descriptor-URL path exists to give it.
     *
     * <p>
     * <strong>The mark is the only thing tolerated.</strong> Leading whitespace before a declaration is malformed XML
     * rather than an encoding artefact, and a document carrying it is still refused: stripping a BOM finishes a decode,
     * while trimming would forgive a broken document, and the two are not the same favour.
     */
    private static String withoutByteOrderMark(String xml) {

        return xml.isEmpty() || xml.charAt(0) != '\uFEFF' ? xml : xml.substring(1);
    }

    // ── Field extraction ───────────────────────────────────────────────────────

    private String extractEntityId(Document doc) {
        Element root = doc.getDocumentElement();
        String entityId = root.getAttribute("entityID");
        if (entityId == null || entityId.isBlank()) {
            throw new BadSsoMetadataException("SAML metadata is missing the entityID attribute on EntityDescriptor");
        }
        return entityId;
    }

    /**
     * The SSO destination for the binding the broker actually uses.
     *
     * <p>
     * A descriptor may declare one endpoint per binding, and Entra declares two. Taking the first element regardless of
     * binding worked only because Entra serves the same Location for both; a provider that does not would receive a
     * POST AuthnRequest at its redirect endpoint, since {@code SsoProviderConfigMapper} sets
     * {@code postBindingAuthnRequest}.
     */
    private String extractSsoUrl(Document doc) {

        var services = doc.getElementsByTagNameNS(NS_METADATA, "SingleSignOnService");
        var post = locationOfBinding(services, BINDING_POST);
        var location = post != null ? post : locationOfBinding(services, BINDING_REDIRECT);
        if (location == null) {
            throw new BadSsoMetadataException(
                    "SAML metadata declares no SingleSignOnService with an HTTP-POST or HTTP-Redirect binding");
        }
        return location;
    }

    private String locationOfBinding(NodeList services, String binding) {

        for (var i = 0; i < services.getLength(); i++) {
            var service = (Element) services.item(i);
            var location = service.getAttribute("Location");
            if (binding.equals(service.getAttribute("Binding")) && !location.isBlank()) {
                return location;
            }
        }
        return null;
    }

    /**
     * Every certificate the document offers for signing, in document order, with duplicates removed.
     *
     * <p>
     * A live Entra directory publishes fifteen of them tenant-wide and three app-scoped, at rest, so there is no single
     * certificate to pick and nothing about the ordering says the first is the one signing assertions. Keycloak accepts
     * a comma-separated list on the manual field and caches every certificate itself when the descriptor URL is in use,
     * so handing over all of them is what makes both paths correct rather than lucky.
     *
     * <p>
     * Confined to {@code KeyDescriptor} elements that are descendants of an {@code IDPSSODescriptor}, and among those
     * to ones whose {@code use} is signing or unstated. An encryption key is not a signing key, and a real Entra
     * document republishes the same signing keys under the {@code fed:SecurityTokenServiceType} and
     * {@code fed:ApplicationServiceType} {@code RoleDescriptor}s alongside {@code IDPSSODescriptor}; neither of those
     * validates an assertion from this IdP. A document with no {@code IDPSSODescriptor} declares no
     * {@code SingleSignOnService} either, which {@link #extractSsoUrl} already refuses, so confining the scan here
     * rejects nothing that was not already going to be rejected. Deduplicated because the same certificate may
     * legitimately be declared twice inside one role descriptor.
     */
    private List<String> extractCertificates(Document doc) {

        var idpDescriptors = doc.getElementsByTagNameNS(NS_METADATA, "IDPSSODescriptor");
        var certificates = new LinkedHashSet<String>();
        for (var i = 0; i < idpDescriptors.getLength(); i++) {
            var idp = (Element) idpDescriptors.item(i);
            var descriptors = idp.getElementsByTagNameNS(NS_METADATA, "KeyDescriptor");
            for (var j = 0; j < descriptors.getLength(); j++) {
                var descriptor = (Element) descriptors.item(j);
                var use = descriptor.getAttribute("use");
                if (use.isBlank() || "signing".equals(use)) {
                    addCertificatesOf(descriptor, certificates);
                }
            }
        }
        if (certificates.isEmpty()) {
            throw new BadSsoMetadataException("SAML metadata offers no signing X509Certificate");
        }
        return List.copyOf(certificates);
    }

    private void addCertificatesOf(Element descriptor, Set<String> into) {

        var nodes = descriptor.getElementsByTagNameNS(NS_DSIG, "X509Certificate");
        for (var i = 0; i < nodes.getLength(); i++) {
            var text = nodes.item(i).getTextContent();
            if (text != null && !text.isBlank()) {
                into.add(text.trim());
            }
        }
    }
}
