import { fireEvent, render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useRecordFollowUp } from "@/features/events/api/use-session";
import type { Session } from "@/features/events/domain/session";
import { RecordingLink } from "@/features/events/ui/RecordingLink";
import { aScheduledSession } from "@/test/session-fixture";

vi.mock("@/features/events/api/use-session");
vi.mock("@/features/events/api/use-going", () => ({
  useGoing: () => ({ data: [], isPending: false, isError: false }),
}));
vi.mock("@/features/events/api/use-action-items", () => ({
  useActionItems: () => ({ data: undefined }),
}));

beforeEach(() => {
  vi.mocked(useRecordFollowUp).mockReturnValue({
    mutate: vi.fn(),
    isPending: false,
    error: null,
  } as unknown as ReturnType<typeof useRecordFollowUp>);
});

function held(overrides: Partial<Session> = {}) {
  return aScheduledSession({
    id: 10,
    status: "HELD",
    recordingUrl: null,
    notes: null,
    ...overrides,
  });
}

function renderLink(session = held(), canManage = false) {
  return render(
    <RecordingLink slug="guild" session={session} canManage={canManage} />,
  );
}

describe("RecordingLink", () => {
  it("links straight out to the recording", () => {
    renderLink(held({ recordingUrl: "https://meet.example/rec/10" }));

    const link = screen.getByRole("link", { name: "Watch the recording" });
    expect(link).toHaveAttribute("href", "https://meet.example/rec/10");
  });

  /** A member cannot add one, so an absence they cannot act on is stated by saying nothing. */
  it("says nothing to a member when no recording was captured", () => {
    const { container } = renderLink();

    expect(container).toBeEmptyDOMElement();
  });

  it("invites an organizer to add the one that is missing", () => {
    renderLink(held(), true);

    expect(
      screen.getByRole("button", { name: /add a recording/i }),
    ).toBeInTheDocument();
  });

  it("opens the capture dialog from that invitation", () => {
    renderLink(held(), true);

    fireEvent.click(screen.getByRole("button", { name: /add a recording/i }));

    expect(screen.getByRole("dialog")).toBeInTheDocument();
  });

  /**
   * Once there is a recording the link opens it and nothing more: editing lives in the session's
   * actions menu, so an organizer is never offered two controls for one fact.
   */
  it("offers an organizer no second control once a recording exists", () => {
    renderLink(held({ recordingUrl: "https://meet.example/rec/10" }), true);

    expect(
      screen.getByRole("link", { name: "Watch the recording" }),
    ).toBeInTheDocument();
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });

  /** A session that was never held has no recording to state and none to ask for. */
  it("says nothing at all before the session is held", () => {
    const { container } = renderLink(
      aScheduledSession({ id: 10, status: "SCHEDULED" }),
      true,
    );

    expect(container).toBeEmptyDOMElement();
  });
});
