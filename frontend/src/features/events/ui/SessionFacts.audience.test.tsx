import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import type { SessionAudience } from "@/features/events/domain/audience";
import { SessionFacts } from "@/features/events/ui/SessionFacts";
import { aScheduledSession } from "@/test/session-fixture";

const RECORDED: SessionAudience = {
  recorded: true,
  attendedCount: 14,
  selfAttended: false,
  people: null,
  guests: null,
};

function renderHeld(audience: SessionAudience) {
  render(
    <SessionFacts
      session={aScheduledSession({ status: "HELD", audience })}
      phase="held"
    />,
  );
}

describe("SessionFacts audience", () => {
  it("states how many attended once the audience is recorded", () => {
    // when
    renderHeld(RECORDED);

    // then
    expect(screen.getByText("14 in the room")).toBeInTheDocument();
  });

  it("states no attended count before the audience is recorded", () => {
    // when
    renderHeld({ ...RECORDED, recorded: false, attendedCount: null });

    // then
    expect(screen.queryByText(/in the room/)).toBeNull();
  });

  it("marks the session as attended for a reader in its audience", () => {
    // when
    renderHeld({ ...RECORDED, selfAttended: true });

    // then
    expect(screen.getByText("attended")).toBeInTheDocument();
  });

  it("leaves the Attended marker off for a reader not in the audience", () => {
    // when
    renderHeld(RECORDED);

    // then
    expect(screen.queryByText("attended")).toBeNull();
  });
});
