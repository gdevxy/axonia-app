import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { PROVIDER_CATALOGUE } from "@/cloud/features/sso/domain/provider-catalogue";
import { ConnectionCataloguePicker } from "@/cloud/features/sso/ui/ConnectionCataloguePicker";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

describe("ConnectionCataloguePicker", () => {
  // Two tiles share the label "Microsoft Entra ID", so a tile can only be found unambiguously by
  // its own description, never by the label alone.
  it("offers every catalogue entry, each findable by its own description", () => {
    render(
      <ConnectionCataloguePicker
        isOpen
        onOpenChange={vi.fn()}
        onSelect={vi.fn()}
      />,
    );

    for (const entry of PROVIDER_CATALOGUE) {
      expect(
        screen.getByRole("radio", { name: new RegExp(entry.description) }),
      ).toBeVisible();
    }
  });

  // Every tile carries a mark, and only one of them is a logo. A catalogue where the branded
  // entry has artwork and the generic ones have blanks reads as two images that failed to load.
  it("marks every tile, with the vendor's own logo where there is one", () => {
    render(
      <ConnectionCataloguePicker
        isOpen
        onOpenChange={vi.fn()}
        onSelect={vi.fn()}
      />,
    );

    // Queried off the document rather than the render container: the dialog is portalled, so a
    // container-scoped query finds an empty tree and passes nothing.
    const marks = [...document.querySelectorAll("label svg")];

    expect(marks).toHaveLength(4);
    expect(marks[0]).toHaveAttribute("viewBox", "0 0 23 23");
    expect(marks[1]).toHaveAttribute("viewBox", "0 0 23 23");
    expect(marks[2]).toHaveClass("lucide-fingerprint-pattern");
    expect(marks[3]).toHaveClass("lucide-fingerprint-pattern");
  });

  it("hands back the whole entry, protocol included, for the one chosen", async () => {
    const onSelect = vi.fn();
    render(
      <ConnectionCataloguePicker
        isOpen
        onOpenChange={vi.fn()}
        onSelect={onSelect}
      />,
    );

    await user.click(screen.getByRole("radio", { name: /Generic SAML/ }));
    await user.click(screen.getByRole("button", { name: "Continue" }));

    expect(onSelect).toHaveBeenCalledWith(
      expect.objectContaining({ id: "generic-saml", protocol: "SAML" }),
    );
  });

  // Both Entra tiles carry the label "Microsoft Entra ID", so the one under test must be reached
  // by its own description, never by a "SAML" match on the accessible name (that would also match
  // the Generic SAML tile).
  it("tells the two Entra tiles apart by description when one is chosen", async () => {
    const onSelect = vi.fn();
    render(
      <ConnectionCataloguePicker
        isOpen
        onOpenChange={vi.fn()}
        onSelect={onSelect}
      />,
    );

    const entraSaml = PROVIDER_CATALOGUE.find(
      (entry) => entry.id === "entra-saml",
    );
    if (entraSaml === undefined) {
      throw new Error("entra-saml is missing from the catalogue");
    }

    await user.click(
      screen.getByRole("radio", { name: new RegExp(entraSaml.description) }),
    );
    await user.click(screen.getByRole("button", { name: "Continue" }));

    expect(onSelect).toHaveBeenCalledWith(
      expect.objectContaining({
        id: "entra-saml",
        protocol: "SAML",
        provider: "ENTRA",
      }),
    );
  });

  it("asks for nothing when it is dismissed", async () => {
    const onOpenChange = vi.fn();
    const onSelect = vi.fn();
    render(
      <ConnectionCataloguePicker
        isOpen
        onOpenChange={onOpenChange}
        onSelect={onSelect}
      />,
    );

    await user.click(screen.getByRole("button", { name: "Cancel" }));

    expect(onSelect).not.toHaveBeenCalled();
    expect(onOpenChange).toHaveBeenCalledWith(false);
  });

  it("draws nothing while it is closed", () => {
    render(
      <ConnectionCataloguePicker
        isOpen={false}
        onOpenChange={vi.fn()}
        onSelect={vi.fn()}
      />,
    );

    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });
});
