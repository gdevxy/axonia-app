import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useFeedbackSectionShows } from "@/features/events/api/use-session-feedback";
import type { Session } from "@/features/events/domain/session";
import {
  SessionOwed,
  SessionRecord,
} from "@/features/events/ui/SessionOutcomes";
import { aScheduledSession, aSection, aSlot } from "@/test/session-fixture";

vi.mock("@/features/events/api/use-session-feedback");
vi.mock("@/features/events/ui/SessionActionPoints", () => ({
  SessionActionPoints: () => <p>action points</p>,
}));
vi.mock("@/features/events/ui/SessionToVerify", () => ({
  SessionToVerify: () => <p>to verify</p>,
}));
vi.mock("@/features/knowledge/ui/SessionOrphanResources", () => ({
  SessionOrphanResources: () => <p>resources</p>,
}));
vi.mock("@/features/events/ui/SessionFeedback", () => ({
  SessionFeedback: () => <p>feedback</p>,
  SessionFeedbackResult: () => <p>how it landed</p>,
}));

const held = aScheduledSession({
  status: "HELD",
  scheduledAt: "2026-08-15T18:00:00Z",
  sections: [aSection({ slots: [aSlot()] })],
});

const said = (container: HTMLElement) =>
  [...container.querySelectorAll("p")].map((line) => line.textContent);

beforeEach(() => {
  vi.mocked(useFeedbackSectionShows).mockReturnValue(false);
});

describe("SessionOwed", () => {
  it("asks how it was ahead of what must be verified, under the anchor a mail links to", () => {
    // given
    vi.mocked(useFeedbackSectionShows).mockReturnValue(true);

    // when
    const { container } = render(<SessionOwed slug="dojo" session={held} />);

    // then
    expect(said(container)).toEqual(["feedback", "to verify"]);
    expect(screen.getByText("feedback").closest("section")).toHaveAttribute(
      "id",
      "feedback",
    );
  });

  it("spends no part on feedback nobody is asked for", () => {
    // when
    const { container } = render(<SessionOwed slug="dojo" session={held} />);

    // then
    expect(said(container)).toEqual(["to verify"]);
  });
});

describe("SessionRecord", () => {
  it("tells how a held session landed, what it raised and what it left", () => {
    // when
    const { container } = render(
      <SessionRecord slug="dojo" session={held} canManage />,
    );

    // then
    expect(said(container)).toEqual([
      "how it landed",
      "action points",
      "resources",
    ]);
    expect(
      screen.getByText("resources").closest("#session-resources"),
    ).not.toBeNull();
  });

  it.each<[string, Partial<Session>]>([
    ["has not happened yet", { scheduledAt: "2099-01-01T10:00:00Z" }],
    ["still waits on an answer", { scheduledAt: "2020-01-01T10:00:00Z" }],
    ["was cancelled", { status: "CANCELLED" }],
  ])("holds no record of a session that %s", (_, overrides) => {
    // when
    const { container } = render(
      <SessionRecord
        slug="dojo"
        session={aScheduledSession(overrides)}
        canManage
      />,
    );

    // then
    expect(said(container)).toEqual([]);
  });
});
