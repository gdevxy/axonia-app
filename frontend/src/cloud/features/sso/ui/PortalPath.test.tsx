import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { PortalPath } from "@/cloud/features/sso/ui/PortalPath";

const SEGMENTS = [
  "Entra portal",
  "Enterprise applications",
  "Single sign-on",
] as const;

describe("PortalPath", () => {
  it("names every step of the click-through, in order", () => {
    render(<PortalPath segments={SEGMENTS} />);

    const steps = screen.getAllByRole("listitem");
    expect(steps.map((step) => step.textContent)).toEqual([...SEGMENTS]);
  });

  // The chevrons carry no information a list does not already carry, and a screen reader that
  // announced one between every step would read a run of punctuation instead of a path.
  it("keeps the separators out of what is announced", () => {
    render(<PortalPath segments={SEGMENTS} />);

    expect(
      screen.getByRole("list", {
        name: "Where to find this in the provider console",
      }),
    ).toHaveTextContent("Entra portalEnterprise applicationsSingle sign-on");
  });

  it("draws no separator before the first step", () => {
    const { container } = render(<PortalPath segments={["Entra portal"]} />);

    expect(container.querySelectorAll("svg")).toHaveLength(0);
  });
});
