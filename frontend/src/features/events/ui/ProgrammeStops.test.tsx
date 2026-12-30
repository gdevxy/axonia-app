import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { ProgrammeStops } from "@/features/events/ui/ProgrammeStops";
import { aSection } from "@/test/session-fixture";

const ROUND_TABLE = aSection({
  id: 1,
  sectionType: "Round Table",
  sectionTypeAccentColor: "#111111",
  title: "Incidents",
});
const DEEP_DIVE = aSection({ id: 2, sectionTypeAccentColor: "#222222" });

function renderStops() {
  return render(
    <ProgrammeStops
      label="Programme"
      stops={[
        { key: 1, section: ROUND_TABLE, at: "10:00", minutes: 10 },
        { key: 2, section: DEEP_DIVE, children: <p>Tracing a request</p> },
      ]}
    />,
  );
}

describe("ProgrammeStops", () => {
  it("names each section, when it starts, how long it takes and what it holds", () => {
    renderStops();
    const [first, second] = within(
      screen.getByRole("list", { name: "Programme" }),
    ).getAllByRole("listitem");

    expect(first).toHaveTextContent("10:00Round Table: Incidents10 min");
    expect(second).toHaveTextContent("Deep DiveTracing a request");
    expect(second).not.toHaveTextContent("min");
  });

  it("runs from each section's colour into the next, and fades after the last", () => {
    const { container } = renderStops();

    expect(
      [...container.querySelectorAll("stop")].map((stop) =>
        stop.getAttribute("stop-color"),
      ),
    ).toEqual(["#111111", "#222222", "#222222", "transparent"]);
  });
});
