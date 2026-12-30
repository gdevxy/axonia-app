import { describe, expect, it } from "vitest";

import {
  acceptsPastedMetadata,
  metadataHealthView,
} from "@/cloud/features/sso/domain/metadata-health";
import { ssoConnection } from "@/cloud/features/sso/domain/sso-connection.test-helpers";

const URL = "https://login.microsoftonline.com/t/federationmetadata.xml";
const CONFIRMED = "2026-09-01T10:00:00Z";
const CHECKED = "2026-09-07T16:41:00Z";

describe("metadataHealthView", () => {
  it("says nothing about a connection resting on a pasted document", () => {
    expect(
      metadataHealthView(
        ssoConnection({ samlMetadataUrl: null, metadataReachable: null }),
      ),
    ).toBeNull();
  });

  it("says nothing about an address nobody has asked yet", () => {
    expect(
      metadataHealthView(
        ssoConnection({ samlMetadataUrl: URL, metadataReachable: null }),
      ),
    ).toBeNull();
  });

  it("dates a confirmed address by its confirmation", () => {
    expect(
      metadataHealthView(
        ssoConnection({
          samlMetadataUrl: URL,
          metadataReachable: true,
          metadataConfirmedAt: CONFIRMED,
        }),
      ),
    ).toEqual({
      tone: "success",
      label: "Metadata URL verified",
      stampedAt: CONFIRMED,
      stampLabel: "Last confirmed",
    });
  });

  // The defect this module exists for: an address that has never answered has not "stopped", and
  // saying so reports a failure that never happened at somebody who has simply not finished.
  it("does not claim a stop for an address that never answered", () => {
    const view = metadataHealthView(
      ssoConnection({
        samlMetadataUrl: URL,
        metadataReachable: false,
        metadataConfirmedAt: null,
        metadataCheckedAt: CHECKED,
      }),
    );

    expect(view?.label).toBe("Metadata URL verification pending");
    expect(view?.tone).toBe("warning");
    // The state has no control beside it, so the sentence has to be the one thing worth knowing:
    // what this costs later. Not when axonia next asks, which is a fact about a sweep.
    expect(view?.detail).toMatch(/rollover needs a newer document/);
    expect(view?.stampedAt).toBe(CHECKED);
    expect(view?.stampLabel).toBe("Last checked");
  });

  /**
   * The same cost, on a connection with no box to paste into. A vendor that publishes one metadata
   * address per application registration has that address derived from two identifiers, so telling
   * an administrator to paste a newer document names a control that is not on their screen.
   */
  it("points a derived address at its identifiers rather than at a paste box", () => {
    const view = metadataHealthView(
      ssoConnection({
        protocol: "SAML",
        provider: "ENTRA",
        samlMetadataUrl: URL,
        metadataReachable: false,
        metadataConfirmedAt: null,
        metadataCheckedAt: CHECKED,
      }),
    );

    expect(view?.detail).toMatch(/directory ID and the application ID/);
    expect(view?.detail).not.toMatch(/paste/i);
  });

  // Nothing broke where the work was never finished, and nothing was chosen where something that
  // worked stopped. Drawing both amber is how the one that needs somebody today reads as the one
  // that can wait.
  it("draws an address that worked and stopped louder than one that never did", () => {
    const stopped = metadataHealthView(
      ssoConnection({
        samlMetadataUrl: URL,
        metadataReachable: false,
        metadataConfirmedAt: CONFIRMED,
      }),
    );
    const never = metadataHealthView(
      ssoConnection({
        samlMetadataUrl: URL,
        metadataReachable: false,
        metadataConfirmedAt: null,
      }),
    );

    expect(stopped?.tone).toBe("danger");
    expect(never?.tone).toBe("warning");
  });

  // The label alone has to carry a chip that draws no sentence, so the one case that does carry
  // one must be saying something the label does not.
  it("only adds a sentence where the label leaves something out", () => {
    const stopped = metadataHealthView(
      ssoConnection({
        samlMetadataUrl: URL,
        metadataReachable: false,
        metadataConfirmedAt: CONFIRMED,
      }),
    );

    expect(stopped?.detail).toMatch(/Sign-in continues/);
    expect(stopped?.label).not.toMatch(/Sign-in/);
  });
});

describe("acceptsPastedMetadata", () => {
  /**
   * The backend rule, mirrored: `resolvedInto` keeps the derived URL whenever the fetch answered or
   * a confirmation already stood, and resolves the document as `document.orElse(pasted)`. So a
   * paste is used on exactly one derived connection - the one whose address has never answered,
   * which `isSamlDraft` leaves brokering nobody until a document arrives.
   */
  it("takes a paste on a derived address that has never answered, and not on one that has", () => {
    const entra = (metadataConfirmedAt: string | null) =>
      acceptsPastedMetadata(
        ssoConnection({
          protocol: "SAML",
          provider: "ENTRA",
          samlMetadataUrl: URL,
          metadataConfirmedAt,
        }),
      );

    expect(entra(null)).toBe(true);
    expect(entra(CONFIRMED)).toBe(false);
  });

  // Every other SAML connection publishes its own address, so a document is the only way it ever
  // gets one and the box is never wrong there.
  it("always takes a paste on a connection that publishes its own address", () => {
    expect(
      acceptsPastedMetadata(
        ssoConnection({
          protocol: "SAML",
          provider: "GENERIC_SAML",
          metadataConfirmedAt: CONFIRMED,
        }),
      ),
    ).toBe(true);
  });

  it("takes none on OIDC, which has no document anywhere", () => {
    expect(acceptsPastedMetadata(ssoConnection({ protocol: "OIDC" }))).toBe(
      false,
    );
  });
});
