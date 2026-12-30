import { render } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { IdpMark } from "@/cloud/features/sso/ui/IdpMark";

function markOf(container: HTMLElement): SVGSVGElement {
  const svg = container.querySelector("svg");
  if (svg === null) throw new Error("no mark was drawn");
  return svg;
}

describe("IdpMark", () => {
  it("draws the Microsoft mark for a provider that federates a Microsoft directory", () => {
    const { container } = render(<IdpMark provider="ENTRA" />);

    expect(markOf(container)).toHaveAttribute("viewBox", "0 0 23 23");
  });

  it("draws the Google mark for a Google connection", () => {
    const { container } = render(<IdpMark provider="GOOGLE" />);

    expect(markOf(container)).toHaveAttribute("viewBox", "0 0 48 48");
  });

  // No tile writes OKTA, but the API accepts it, and axonia holds no Okta artwork. A generic glyph
  // is the honest answer; a mark invented for a vendor would not be.
  it("draws the generic mark for a vendor with no artwork of its own", () => {
    const { container } = render(<IdpMark provider="OKTA" />);

    expect(markOf(container)).toHaveClass("lucide-fingerprint-pattern");
  });

  it("draws the generic mark for both generic entries rather than nothing at all", () => {
    const oidc = render(<IdpMark provider="GENERIC_OIDC" />);
    const saml = render(<IdpMark provider="GENERIC_SAML" />);

    expect(markOf(oidc.container)).toHaveClass("lucide-fingerprint-pattern");
    expect(markOf(saml.container)).toHaveClass("lucide-fingerprint-pattern");
  });

  it("passes its sizing through to whichever mark it draws", () => {
    const { container } = render(
      <IdpMark provider="ENTRA" className="size-5" />,
    );

    expect(markOf(container)).toHaveClass("size-5");
  });
});
