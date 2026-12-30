import { render, screen, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { RunSheet } from "@/features/events/ui/RunSheet";
import { aScheduledSession, aSection, aSlot } from "@/test/session-fixture";

vi.mock("@/features/events/ui/SectionBlock", () => ({
  SectionBlock: ({ section }: { section: { id: number } }) => (
    <div>section {section.id}</div>
  ),
}));

function threeSections() {
  return aScheduledSession({
    scheduledAt: "2026-08-15T18:00:00Z",
    seriesTimeZone: "Europe/Paris",
    durationMinutes: 20,
    sections: [
      aSection({ id: 1, slots: [aSlot({ id: 1, durationMinutes: 10 })] }),
      aSection({ id: 2, slots: [aSlot({ id: 2, durationMinutes: 15 })] }),
      aSection({ id: 3, slots: [aSlot({ id: 3, durationMinutes: 10 })] }),
    ],
  });
}

function renderSheet(session = threeSections()) {
  return render(<RunSheet slug="dojo" session={session} mode="contribute" />);
}

describe("RunSheet", () => {
  it("prints each section's start on the community's own clock", () => {
    renderSheet();
    expect(screen.getByText("20:00")).toBeInTheDocument();
    expect(screen.getByText("20:10")).toBeInTheDocument();
    expect(screen.getByText("20:25")).toBeInTheDocument();
  });

  it("renders one section body per row, in order", () => {
    renderSheet();
    const list = screen.getByRole("list", { name: "Run sheet" });
    expect(
      within(list)
        .getAllByText(/^section /)
        .map((n) => n.textContent),
    ).toEqual(["section 1", "section 2", "section 3"]);
  });

  it("draws one planned-end marker, and says how far past it the session ran", () => {
    renderSheet();
    const marker = screen.getByText(/Planned end/);
    expect(marker).toHaveTextContent("Planned end, ran 15 min over");
  });

  it("draws no marker at all when no budget was set", () => {
    const session = threeSections();
    renderSheet({ ...session, durationMinutes: null });
    expect(screen.queryByText(/Planned end/)).not.toBeInTheDocument();
  });

  it("states a planned end that was met without calling it an overrun", () => {
    const session = threeSections();
    renderSheet({ ...session, durationMinutes: 120 });
    expect(screen.getByText(/Planned end/)).toHaveTextContent("Planned end");
    expect(screen.queryByText(/over/)).not.toBeInTheDocument();
  });

  it("renders nothing for a session nobody has shaped", () => {
    const { container } = renderSheet(aScheduledSession({ sections: [] }));
    expect(container).toBeEmptyDOMElement();
  });

  it("runs the thread in each section's own colour, and in the warning past the planned end", () => {
    const session = threeSections();
    const colors = ["#111111", "#222222", "#333333"];
    const { container } = renderSheet({
      ...session,
      sections: session.sections.map((section, index) => ({
        ...section,
        sectionTypeAccentColor: colors.at(index) ?? null,
      })),
    });
    expect(
      [...container.querySelectorAll("[data-part='band']")].map((band) =>
        band.getAttribute("data-from"),
      ),
    ).toEqual(["#111111", "#222222", "var(--warning)"]);
  });

  it("ends the thread on what it is given to offer, and on nothing otherwise", () => {
    const { rerender } = renderSheet();
    expect(screen.getAllByRole("listitem")).toHaveLength(4);
    rerender(
      <RunSheet
        slug="dojo"
        session={threeSections()}
        mode="contribute"
        foot={<button type="button">Add a section</button>}
      />,
    );
    expect(screen.getAllByRole("listitem")).toHaveLength(5);
    expect(
      screen.getByRole("button", { name: "Add a section" }),
    ).toBeInTheDocument();
  });

  it.each([
    [
      "sends a light down a programme still to come",
      { scheduledAt: "2099-08-15T18:00:00Z" },
      1,
    ],
    ["sends none once the session waits to be closed", {}, 0],
    ["sends none down a held session", { status: "HELD" as const }, 0],
  ])("%s", (_, facts, lights) => {
    const { container } = renderSheet({ ...threeSections(), ...facts });

    expect(container.querySelectorAll(".programme-light")).toHaveLength(lights);
  });
});
