import type {
  IdpProvider,
  SsoProtocol,
} from "@/cloud/features/sso/domain/sso-connection";
import { federatesMicrosoftDirectory } from "@/cloud/features/sso/domain/sso-connection";

export type ProviderCatalogueId =
  "entra" | "entra-saml" | "generic-oidc" | "generic-saml";

export interface ProviderCatalogueEntry {
  id: ProviderCatalogueId;
  label: string;
  /** One sentence naming what the entry actually connects to, never restating the label. */
  description: string;
  protocol: SsoProtocol;
  provider: IdpProvider;
}

/**
 * The four ways into a connection that survive contact, named the way an administrator names
 * them.
 *
 * Entra appears twice, once per protocol, because an administrator does not choose a protocol at
 * all: they discover which blade of the Entra portal their directory's single sign-on is
 * configured in, App registrations or Enterprise applications, and the tile follows whichever one
 * they found, not the other way around. Both descriptions name that blade, and the protocol beside
 * it, because the two tiles share a label and nothing else on the card tells them apart.
 *
 * Okta and Google were probed for a preset here and cut, not merely left generic. Google's OIDC
 * discovery document (`https://accounts.google.com/.well-known/openid-configuration`) names one
 * `issuer` shared by every Google account on earth, personal or Workspace; presetting it would
 * authenticate any gmail.com sign-in rather than the customer's domain, which is a hole, not a
 * preset. Workspace directory SSO is SAML instead, and its metadata is downloaded per app from the
 * customer's own admin console, so there is no template on that branch either. Okta's issuer is
 * not one shape: it varies by host (`okta.com`, `okta-emea.com`, `oktapreview.com`, or a customer's
 * own custom domain), by authorization server (the org server carries no `/oauth2/default`
 * segment, and a custom server carries its own id in place of `default`), and by issuer mode
 * (`ORG_URL`, `CUSTOM_URL`, `DYNAMIC` each answer differently for the same org). A template that
 * varies on three independent axes is not a template. `IdpProvider` still accepts and stores
 * `OKTA` and `GOOGLE` - a connection can be honestly labelled either - but no console tile
 * produces one, because a tile that presets nothing is decoration; see the type's javadoc on the
 * backend for the mirrored reasoning.
 */
export const PROVIDER_CATALOGUE: readonly ProviderCatalogueEntry[] = [
  {
    id: "entra",
    label: "Microsoft Entra ID",
    description:
      "A Microsoft directory connected over OIDC, from an app registration.",
    protocol: "OIDC",
    provider: "ENTRA",
  },
  {
    id: "entra-saml",
    label: "Microsoft Entra ID",
    description:
      "A Microsoft directory connected over SAML, from an enterprise application.",
    protocol: "SAML",
    provider: "ENTRA",
  },
  {
    id: "generic-oidc",
    label: "Generic OIDC",
    description:
      "Any provider that publishes an OpenID Connect discovery document.",
    protocol: "OIDC",
    provider: "GENERIC_OIDC",
  },
  {
    id: "generic-saml",
    label: "Generic SAML",
    description: "Any provider that hands back SAML 2.0 metadata.",
    protocol: "SAML",
    provider: "GENERIC_SAML",
  },
];

export function catalogueEntry(
  id: ProviderCatalogueId,
): ProviderCatalogueEntry {
  const entry = PROVIDER_CATALOGUE.find((candidate) => candidate.id === id);
  if (entry === undefined) {
    throw new Error(`No catalogue entry named ${id}`);
  }
  return entry;
}

/**
 * What a saved connection can honestly be called, total over every stored `provider` value.
 *
 * No catalogue tile writes `OKTA` or `GOOGLE` - both were cut in this slice for presetting
 * nothing - so a row that carries either was written directly against the API, not chosen off a
 * tile that also writes `GENERIC_OIDC`. There is no longer a tile to guess around: the stored
 * value is the only claim that exists, so echoing it back is the honest answer, not an invented
 * one. Only a row with neither a distinct vendor nor a Microsoft directory falls back to the
 * protocol-named generic label.
 */
export function providerLabel(
  provider: IdpProvider,
  protocol: SsoProtocol,
): string {
  if (federatesMicrosoftDirectory(provider)) {
    return "Microsoft Entra ID";
  }
  if (provider === "OKTA") {
    return "Okta";
  }
  if (provider === "GOOGLE") {
    return "Google Workspace";
  }
  return protocol === "SAML" ? "Generic SAML" : "Generic OIDC";
}

/**
 * Whether {@link providerLabel}'s answer already contains the protocol.
 *
 * The generic entries are named for it, so a caller that shows a connection in one line would
 * otherwise render "Generic SAML, SAML". Every other entry names a vendor that speaks both, and
 * Entra is the case that costs real time: two catalogue tiles, two entirely different
 * configuration paths, and one label.
 *
 * This takes only the provider because it assumes {@link providerLabel}'s generic fallback keeps
 * keying off the protocol argument, not the provider. If that fallback were ever changed to key off
 * the provider instead, this function would start suppressing a token the label no longer carries.
 */
export function labelNamesProtocol(provider: IdpProvider): boolean {
  return provider === "GENERIC_OIDC" || provider === "GENERIC_SAML";
}

/**
 * Where a value goes in the provider's own console, as the path clicked through to reach it.
 *
 * A list of segments rather than a sentence, because that is what the thing is: an administrator
 * reads it while clicking, and a sentence made them parse prose to recover an order the path
 * already has. It also stops the copy drifting - a path can gain a segment when a portal gains a
 * card, where a sentence has to be rewritten around it.
 *
 * Every path starts at the portal itself, so the reader never has to work out which console is
 * being described from a blade name alone.
 */
const ENTRA_OIDC_PATH = [
  "Entra portal",
  "App registrations",
  "Authentication",
  "Redirect URIs",
] as const;

/**
 * Where the metadata document is downloaded from, named down to the card rather than the blade.
 *
 * The blade holds four numbered cards and only the third carries a download; stopping at "Single
 * sign-on", as this once did, left the last two clicks to be guessed at in front of a page that
 * offers several documents.
 */
const ENTRA_SAML_DOCUMENT_PATH = [
  "Entra portal",
  "Enterprise applications",
  "Single sign-on",
  "SAML Certificates",
  "Federation Metadata XML",
] as const;

const ENTRA_SAML_ADDRESS_PATH = [
  "Entra portal",
  "Enterprise applications",
  "Single sign-on",
  "Basic SAML Configuration",
] as const;

/**
 * Where the value goes in the provider's own console, for the one provider axonia can answer for.
 *
 * Entra keeps the two protocols in different parts of the portal, and the Single sign-on blade an
 * administrator naturally reaches offers SAML, Password-based and Linked, with no sign of the OIDC
 * fields at all. Reading that as a missing feature rather than a wrong blade cost real time.
 *
 * Null for every other provider, deliberately. A guess at somebody else's console is worse than
 * silence, because it is followed.
 */
export function portalPath(
  provider: IdpProvider,
  protocol: SsoProtocol,
): readonly string[] | null {
  if (!federatesMicrosoftDirectory(provider)) {
    return null;
  }
  return protocol === "SAML" ? ENTRA_SAML_DOCUMENT_PATH : ENTRA_OIDC_PATH;
}

/**
 * Where the SAML addresses are typed in, which is a different question from where the metadata
 * document comes back from and cannot share an answer with it.
 *
 * {@link portalPath} answers one question per protocol, and SAML asks two: the entity ID and the
 * ACS URL are entered under Basic SAML Configuration, while the document handed back is downloaded
 * from the card above it. Overloading the one function would have made whichever caller lost the
 * coin toss name the wrong place, which is the exact mistake both paths exist to prevent.
 *
 * Takes no protocol, because there is only one: nothing outside the SAML branch has these
 * addresses to hand over. Null for every other provider, for {@link portalPath}'s reason.
 */
export function samlAddressPath(
  provider: IdpProvider,
): readonly string[] | null {
  return federatesMicrosoftDirectory(provider) ? ENTRA_SAML_ADDRESS_PATH : null;
}

const ENTRA_DESCRIPTOR_HINT =
  "Feeding this document to Upload metadata file fills both fields above at once.";

const GENERIC_DESCRIPTOR_HINT =
  "For a provider that reads metadata instead of typed fields.";

/**
 * What axonia's own SAML descriptor is good for, which is not the same offer in every console.
 *
 * Entra has no box that accepts this address: its SAML blade takes typed fields or an uploaded
 * file, so the honest offer there is the shortcut - download the document, upload it, and both
 * addresses above are filled without typing either. Naming it "Metadata URL" beside two fields
 * that are typed in read as a third thing to paste somewhere, and an administrator who went
 * looking for the box that takes it did not find one.
 *
 * Every other provider keeps the generic offer, because a provider that polls a descriptor URL is
 * exactly who that field is for.
 */
export function samlDescriptorHint(provider: IdpProvider): string {
  return federatesMicrosoftDirectory(provider)
    ? ENTRA_DESCRIPTOR_HINT
    : GENERIC_DESCRIPTOR_HINT;
}
