import { render, screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import {
  snapshotFixture,
  troubledSnapshotFixture,
} from "@/features/health/domain/snapshot-fixture";
import { WindowReadings } from "@/features/health/ui/figure/WindowReadings";

function reading(name: string) {
  return within(screen.getByRole("article", { name }));
}

describe("WindowReadings", () => {
  it("counts the sessions held with their trend", () => {
    // when
    render(<WindowReadings snapshot={troubledSnapshotFixture()} />);

    // then
    const sessions = reading("Past session");
    expect(sessions.getByText("1")).toBeInTheDocument();
    expect(sessions.getByText("down from 4")).toBeInTheDocument();
  });

  it("counts the talks", () => {
    // when
    render(<WindowReadings snapshot={snapshotFixture()} />);

    // then
    expect(reading("Talks").getByText("13")).toBeInTheDocument();
  });

  it("counts new members with their trend, never joins", () => {
    // when
    render(<WindowReadings snapshot={snapshotFixture()} />);

    // then
    const joined = reading("New members");
    expect(joined.getByText("2")).toBeInTheDocument();
    expect(joined.getByText("up from 0")).toBeInTheDocument();
    expect(screen.queryByText(/joined|joins/)).not.toBeInTheDocument();
  });

  it("says one new member in the singular", () => {
    // given
    const healthy = snapshotFixture();

    // when
    render(
      <WindowReadings
        snapshot={{
          ...healthy,
          membershipGrowth: { ...healthy.membershipGrowth, joins: 1 },
        }}
      />,
    );

    // then
    expect(reading("New member").getByText("1")).toBeInTheDocument();
  });

  it("reads people involved as a count with its members, never a share", () => {
    // when
    render(<WindowReadings snapshot={snapshotFixture()} />);

    // then
    const people = reading("People involved");
    expect(people.getByText("15")).toBeInTheDocument();
    expect(people.getByText("2 of them members")).toBeInTheDocument();
    expect(screen.queryByText(/%/)).not.toBeInTheDocument();
  });

  it("says all members when everybody involved is one", () => {
    // when
    render(<WindowReadings snapshot={troubledSnapshotFixture()} />);

    // then
    expect(reading("People involved").getByText("all members")).toBeVisible();
  });

  it("says none of them members when nobody involved is one", () => {
    // given
    const snapshot = snapshotFixture();
    snapshot.people = { ...snapshot.people, members: 0 };

    // when
    render(<WindowReadings snapshot={snapshot} />);

    // then
    expect(
      reading("People involved").getByText("none of them members"),
    ).toBeVisible();
  });

  it("says one of them a member in the singular", () => {
    // given
    const snapshot = snapshotFixture();
    snapshot.people = { ...snapshot.people, members: 1 };

    // when
    render(<WindowReadings snapshot={snapshot} />);

    // then
    expect(
      reading("People involved").getByText("1 of them a member"),
    ).toBeVisible();
  });

  it("says nobody yet rather than members when nobody was involved", () => {
    // given
    const snapshot = snapshotFixture();
    snapshot.people = {
      involved: 0,
      members: 0,
      trend: { previous: 0, direction: "FLAT" },
      unrecordedSessions: 0,
    };

    // when
    render(<WindowReadings snapshot={snapshot} />);

    // then
    const people = reading("People involved");
    expect(people.getByText("Nobody yet")).toBeVisible();
    expect(people.queryByText(/members?$/)).not.toBeInTheDocument();
    expect(people.queryByText("same as before")).not.toBeInTheDocument();
  });

  it("says nobody this window, not yet, after the window before had people", () => {
    // given
    const snapshot = snapshotFixture();
    snapshot.people = {
      involved: 0,
      members: 0,
      trend: { previous: 4, direction: "DOWN" },
      unrecordedSessions: 0,
    };

    // when
    render(<WindowReadings snapshot={snapshot} />);

    // then
    const people = reading("People involved");
    expect(people.getByText("Nobody this window")).toBeVisible();
    expect(people.queryByText("Nobody yet")).not.toBeInTheDocument();
    expect(people.getByText("down from 4")).toBeInTheDocument();
  });
});
