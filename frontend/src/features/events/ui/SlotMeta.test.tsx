import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { SlotMeta } from "@/features/events/ui/SlotMeta";

const slotFixture = {
  id: 1,
  sectionId: 2,
  position: 0,
  presenterUserIds: [] as string[],
  topicId: null as number | null,
  title: null as string | null,
  notes: null as string | null,
  durationMinutes: 20,
  tags: [] as string[],
};

const longNotes =
  "News and guidance on SonarCloud: how to log in via GitHub, navigate organisational " +
  "settings, and use rules, quality profiles and quality gates to enforce code standards.";

describe("SlotMeta", () => {
  it("renders the description", () => {
    render(<SlotMeta slot={{ ...slotFixture, notes: "An abstract" }} />);
    expect(screen.getByText("An abstract")).toBeInTheDocument();
  });

  // Not merely "no text": no element either. An empty box would still be a flex child of the
  // slot card, and would draw the card's row gap on both of its sides.
  it("renders nothing for an open, note-less, topic-less, tag-less slot", () => {
    const { container } = render(<SlotMeta slot={slotFixture} />);
    expect(container.firstChild).toBeNull();
  });

  it("says when the talk came from an idea", () => {
    render(<SlotMeta slot={{ ...slotFixture, topicId: 42 }} />);
    expect(screen.getByText("From an idea")).toBeInTheDocument();
  });

  it("shows a slot's topics", () => {
    render(
      <SlotMeta slot={{ ...slotFixture, tags: ["kafka", "streaming"] }} />,
    );
    expect(screen.getByText("#kafka")).toBeInTheDocument();
    expect(screen.getByText("#streaming")).toBeInTheDocument();
  });

  it("shows a long description whole, its lines kept", () => {
    render(<SlotMeta slot={{ ...slotFixture, notes: longNotes }} />);
    expect(screen.getByText(longNotes)).toHaveClass("whitespace-pre-line");
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});
