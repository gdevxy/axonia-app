import { render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useRecordFollowUp } from "@/features/events/api/use-session";
import type { Session } from "@/features/events/domain/session";
import {
  sessionPhase,
  sessionStatusChip,
} from "@/features/events/domain/session-phase";
import { SessionCard } from "@/features/events/ui/SessionCard";
import { aScheduledSession } from "@/test/session-fixture";

vi.mock("@/features/events/api/use-section-types", () => ({
  useSectionTypes: () => ({ data: [] }),
}));
vi.mock("@/features/events/api/use-session-structure", () => ({
  useAddSection: () => ({ mutate: vi.fn(), isPending: false, error: null }),
}));
vi.mock("@/features/events/api/use-session-feedback", () => ({
  useFeedbackSectionShows: () => false,
}));
vi.mock("@/features/events/ui/WhatCameBefore", () => ({
  WhatCameBefore: () => null,
}));
vi.mock("@/features/events/ui/SessionNeighbours", () => ({
  SessionNeighbours: () => null,
}));
vi.mock("@/features/events/ui/SectionBlock", () => ({
  SectionBlock: () => null,
}));
vi.mock("@/features/knowledge/ui/SessionOrphanResources", () => ({
  SessionOrphanResources: () => null,
}));
vi.mock("@/features/events/ui/SessionToVerify", () => ({
  SessionToVerify: () => null,
}));
vi.mock("@/features/events/ui/SessionFeedback", () => ({
  SessionFeedback: () => null,
  SessionFeedbackResult: () => null,
}));
vi.mock("@/features/events/ui/SessionActionPoints", () => ({
  SessionActionPoints: () => null,
}));
vi.mock("@/features/events/api/use-session", async (importOriginal) => ({
  ...(await importOriginal<object>()),
  useRecordFollowUp: vi.fn(),
}));

beforeEach(() => {
  vi.mocked(useRecordFollowUp).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
    error: null,
  } as unknown as ReturnType<typeof useRecordFollowUp>);
});

function renderCard(session: Session, canManage = false) {
  return render(
    <SessionCard
      slug="backend-guild"
      session={session}
      phase={sessionPhase(session)}
      statusChip={sessionStatusChip(session)}
      canManage={canManage}
    />,
  );
}

const held = aScheduledSession({
  id: 9,
  scheduledAt: "2020-01-01T18:00:00Z",
  status: "HELD",
});

describe("SessionCard - the recording", () => {
  it("offers the recording under the facts", () => {
    renderCard({ ...held, recordingUrl: "https://meet.example/rec/9" });

    expect(
      screen.getByRole("link", { name: "Watch the recording" }),
    ).toHaveAttribute("href", "https://meet.example/rec/9");
  });

  it("asks an organizer for the one that is missing", () => {
    renderCard(held, true);

    expect(
      screen.getByRole("button", { name: "Add a recording" }),
    ).toBeInTheDocument();
  });

  it("says nothing to a member who cannot add one", () => {
    renderCard(held);

    expect(screen.queryByText(/recording/i)).not.toBeInTheDocument();
  });
});
