import { describe, expect, it } from "vitest";

import {
  catalogueEntry,
  labelNamesProtocol,
  portalPath,
  PROVIDER_CATALOGUE,
  providerLabel,
  samlAddressPath,
  samlDescriptorHint,
} from "@/cloud/features/sso/domain/provider-catalogue";

describe("provider catalogue", () => {
  it("offers the four entries that survived the preset probe", () => {
    expect(PROVIDER_CATALOGUE.map((entry) => entry.label)).toEqual([
      "Microsoft Entra ID",
      "Microsoft Entra ID",
      "Generic OIDC",
      "Generic SAML",
    ]);
  });

  it("carries no tile for Okta or Google, which preset nothing", () => {
    const ids: readonly string[] = PROVIDER_CATALOGUE.map((entry) => entry.id);

    expect(ids).not.toContain("okta");
    expect(ids).not.toContain("google");
  });

  it("keeps Entra the only provider that reaches a Microsoft directory", () => {
    expect(
      PROVIDER_CATALOGUE.filter((entry) => entry.provider === "ENTRA").map(
        (entry) => entry.id,
      ),
    ).toEqual(["entra", "entra-saml"]);
  });

  it("offers Entra twice, once per protocol, and no protocol toggle", () => {
    const entra = PROVIDER_CATALOGUE.filter((e) => e.provider === "ENTRA");

    expect(entra.map((e) => e.protocol)).toEqual(["OIDC", "SAML"]);
  });

  // The two tiles share a label, so the description is the only thing telling them apart, and an
  // administrator tells them apart by what they found in the Entra portal rather than by a
  // protocol they never chose. Naming the blade without the protocol leaves the tile unreadable to
  // somebody handed a protocol by their own IT; naming the protocol without the blade leaves it
  // unreadable to everybody else.
  it("names both the protocol and the portal blade on each Entra tile", () => {
    expect(catalogueEntry("entra").description).toMatch(
      /OIDC.*app registration/,
    );
    expect(catalogueEntry("entra-saml").description).toMatch(
      /SAML.*enterprise application/,
    );
  });

  it("names the two entries that speak SAML", () => {
    expect(
      PROVIDER_CATALOGUE.filter((entry) => entry.protocol === "SAML").map(
        (entry) => entry.id,
      ),
    ).toEqual(["entra-saml", "generic-saml"]);
  });

  it("refuses an id no entry carries rather than answering undefined", () => {
    expect(() => catalogueEntry("ping" as never)).toThrow(
      /no catalogue entry/i,
    );
  });
});

describe("providerLabel", () => {
  it("names a stored generic OIDC connection by its protocol", () => {
    expect(providerLabel("GENERIC_OIDC", "OIDC")).toBe("Generic OIDC");
  });

  it("names a stored generic SAML connection by its protocol", () => {
    expect(providerLabel("GENERIC_SAML", "SAML")).toBe("Generic SAML");
  });

  it("names Entra, which is the one provider stored distinctly", () => {
    expect(providerLabel("ENTRA", "OIDC")).toBe("Microsoft Entra ID");
  });

  // No tile writes OKTA or GOOGLE anymore, so a row that carries either was written directly
  // against the API and is making an unambiguous claim, not a guess the label would be inventing.
  it("names a stored Okta connection, though no tile produces one", () => {
    expect(providerLabel("OKTA", "OIDC")).toBe("Okta");
  });

  it("names a stored Google connection, though no tile produces one", () => {
    expect(providerLabel("GOOGLE", "OIDC")).toBe("Google Workspace");
  });
});

describe("labelNamesProtocol", () => {
  it("is true for the generic entries, whose label already carries the protocol", () => {
    expect(labelNamesProtocol("GENERIC_OIDC")).toBe(true);
    expect(labelNamesProtocol("GENERIC_SAML")).toBe(true);
  });

  it("is false for a vendor whose name says nothing about the protocol", () => {
    expect(labelNamesProtocol("ENTRA")).toBe(false);
    expect(labelNamesProtocol("OKTA")).toBe(false);
    expect(labelNamesProtocol("GOOGLE")).toBe(false);
  });
});

describe("portalPath", () => {
  it("sends an Entra OIDC administrator to App registrations", () => {
    expect(portalPath("ENTRA", "OIDC")).toEqual([
      "Entra portal",
      "App registrations",
      "Authentication",
      "Redirect URIs",
    ]);
  });

  // The blade holds four numbered cards and only the third carries a download, so a path stopping
  // at "Single sign-on" leaves the last two clicks to be guessed at.
  it("sends an Entra SAML administrator all the way to the document", () => {
    expect(portalPath("ENTRA", "SAML")).toEqual([
      "Entra portal",
      "Enterprise applications",
      "Single sign-on",
      "SAML Certificates",
      "Federation Metadata XML",
    ]);
  });

  it("starts every path at the portal it describes", () => {
    expect(portalPath("ENTRA", "OIDC")?.[0]).toBe("Entra portal");
    expect(portalPath("ENTRA", "SAML")?.[0]).toBe("Entra portal");
    expect(samlAddressPath("ENTRA")?.[0]).toBe("Entra portal");
  });

  it("says nothing about a portal it does not know", () => {
    expect(portalPath("GENERIC_OIDC", "OIDC")).toBeNull();
    expect(portalPath("GENERIC_SAML", "SAML")).toBeNull();
    expect(portalPath("OKTA", "OIDC")).toBeNull();
    expect(portalPath("GOOGLE", "OIDC")).toBeNull();
  });
});

describe("samlAddressPath", () => {
  it("sends the SAML addresses to Basic SAML Configuration", () => {
    expect(samlAddressPath("ENTRA")).toEqual([
      "Entra portal",
      "Enterprise applications",
      "Single sign-on",
      "Basic SAML Configuration",
    ]);
  });

  // Two questions, two answers. The card an administrator types the addresses into is not the card
  // the metadata document is downloaded from, so a shared path would be wrong for one of the two
  // callers whatever it said.
  it("answers a different place than the metadata document comes from", () => {
    expect(samlAddressPath("ENTRA")).not.toEqual(portalPath("ENTRA", "SAML"));
  });

  it("names no place in a console it does not know", () => {
    expect(samlAddressPath("GENERIC_SAML")).toBeNull();
    expect(samlAddressPath("GENERIC_OIDC")).toBeNull();
    expect(samlAddressPath("OKTA")).toBeNull();
    expect(samlAddressPath("GOOGLE")).toBeNull();
  });
});

describe("samlDescriptorHint", () => {
  // Entra has no box that takes the address at all, so the only honest offer there is the upload
  // shortcut. Offering it as something a provider "reads" sent an administrator hunting for a
  // field that does not exist.
  it("offers Entra the upload shortcut rather than a URL to paste", () => {
    expect(samlDescriptorHint("ENTRA")).toMatch(/Upload metadata file/);
  });

  it("keeps the generic offer for a provider that polls a descriptor", () => {
    expect(samlDescriptorHint("GENERIC_SAML")).toMatch(/reads metadata/);
    expect(samlDescriptorHint("OKTA")).toMatch(/reads metadata/);
  });
});
