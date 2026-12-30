import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import type { HealthSnapshot } from "@/features/health/domain/health";
import {
  learningFixture,
  snapshotFixture,
} from "@/features/health/domain/snapshot-fixture";
import { PayoffQuestion } from "@/features/health/ui/questions/PayoffQuestion";
import { factText as fact } from "@/test/health-view";

function withReuse(reuse: Partial<HealthSnapshot["reuse"]>): HealthSnapshot {
  const snapshot = snapshotFixture();
  return { ...snapshot, reuse: { ...snapshot.reuse, ...reuse } };
}

describe("PayoffQuestion", () => {
  it("is headed by its question and judged by the payoff pill", () => {
    // when
    render(<PayoffQuestion snapshot={snapshotFixture()} />);

    // then
    expect(
      screen.getByRole("heading", { name: "Is it paying off?" }),
    ).toBeVisible();
    expect(screen.getByText("No payoff yet")).toHaveAttribute(
      "data-level",
      "QUIET",
    );
  });

  it("is judged by the combined payoff, not by reuse alone", () => {
    // given
    const snapshot = snapshotFixture({
      learning: learningFixture,
      payoff: { code: "LEARNING_A_LOT", level: "GREAT" },
    });

    // when
    render(<PayoffQuestion snapshot={snapshot} />);

    // then
    expect(screen.getByText("Learning a lot")).toHaveAttribute(
      "data-level",
      "GREAT",
    );
    expect(screen.queryByText("No payoff yet")).not.toBeInTheDocument();
  });

  it("sets the Library beside what was said in the room", () => {
    // when
    render(
      <PayoffQuestion
        snapshot={snapshotFixture({ learning: learningFixture })}
      />,
    );

    // then
    expect(
      screen.getByRole("heading", { name: "What happens to the Library" }),
    ).toBeVisible();
    expect(screen.getByRole("heading", { name: "In the room" })).toBeVisible();
    expect(
      screen.getByRole("img", { name: "Learned 8.3 out of 10" }),
    ).toBeVisible();
  });

  it("narrows the Library in three steps", () => {
    // when
    render(<PayoffQuestion snapshot={snapshotFixture()} />);

    // then
    expect(screen.getByText("opened from the Library")).toBeVisible();
    expect(screen.getByText("saved to come back to")).toBeVisible();
    expect(screen.getByText("confirmed it helped")).toBeVisible();
  });

  it("states its findings beside its evidence", () => {
    // given
    const snapshot = snapshotFixture({
      diagnosis: {
        findings: [
          { kind: "GAP", code: "INTEREST_WITHOUT_PAYOFF" },
          { kind: "STRENGTH", code: "ON_RHYTHM" },
          { kind: "STRENGTH", code: "LEARNING_LANDS" },
        ],
      },
      learning: learningFixture,
    });

    // when
    render(<PayoffQuestion snapshot={snapshot} />);

    // then
    expect(
      screen.getByText("0 saved, none confirmed helpful yet."),
    ).toBeVisible();
    expect(
      screen.getByText("Attendees report learning a lot: 8.3 out of 10."),
    ).toBeVisible();
    expect(
      screen.queryByText("Sessions keep a steady rhythm."),
    ).not.toBeInTheDocument();
  });

  it.each([
    {
      name: "what was learned when that is what pays off",
      snapshot: snapshotFixture({
        learning: learningFixture,
        payoff: learningFixture.status,
      }),
      caption: "learned, by the people in the room",
      answer: "8.3 out of 10 learned, by the people in the room",
    },
    {
      name: "the confirmed help before the saves",
      snapshot: withReuse({ helped: 1, saves: 5 }),
      caption: "the Library is confirmed to have helped",
      answer: "1 time the Library is confirmed to have helped",
    },
    {
      name: "the saves when no help is confirmed",
      snapshot: withReuse({ helped: 0, saves: 5 }),
      caption: "and no confirmation of help so far",
      answer: "5 saves and no confirmation of help so far",
    },
    {
      name: "the openings when nothing was saved",
      snapshot: snapshotFixture(),
      caption: "of what the Library holds",
      answer: "2 openings of what the Library holds",
    },
  ])("answers with $name", ({ snapshot, caption, answer }) => {
    // when
    render(<PayoffQuestion snapshot={snapshot} />);

    // then
    expect(fact(caption)).toBe(answer);
  });
});
