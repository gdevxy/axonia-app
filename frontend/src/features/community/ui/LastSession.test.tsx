import { screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useActionItems } from "@/features/events/api/use-action-items";
import { useLastHeldSession } from "@/features/events/api/use-sessions";
import {
  HELD,
  mockQueries,
  mockReader,
  renderLastSession,
} from "@/test/last-session-view";
import { aScheduledSession, aSection, aSlot } from "@/test/session-fixture";

vi.mock("@/features/events/api/use-sessions");
vi.mock("@/features/events/api/use-action-items");
vi.mock("@/features/identity/api/use-me");
vi.mock("@/features/identity/api/use-users");
vi.mock("@/features/knowledge/api/use-session-resources");

beforeEach(() => {
  vi.clearAllMocks();
  mockReader();
  mockQueries();
});

describe("LastSession", () => {
  /** A session is known by what it was about, the name the server gives it everywhere. */
  it("leads with what the last held session was about, and links to it", () => {
    renderLastSession();

    expect(
      screen.getByRole("link", { name: /cutting our p95 in half/i }),
    ).toHaveAttribute("href", "/communities/guild/sessions/10");
  });

  it("credits whoever presented another talk", () => {
    // given
    mockQueries({
      lastHeld: aScheduledSession({
        ...HELD,
        sections: [
          aSection({
            slots: [
              aSlot({ id: 1, title: "Cutting our p95 in half" }),
              aSlot({ id: 2, title: "Next", presenterUserIds: ["carol"] }),
            ],
          }),
        ],
      }),
    });

    // when
    renderLastSession();

    // then
    expect(screen.getByText("Carol Chen")).toBeInTheDocument();
  });

  it("states the session's own facts in one sentence", () => {
    renderLastSession();

    expect(
      screen.getByText(/1 talk, 60 min, 9 in the room$/),
    ).toBeInTheDocument();
  });

  /**
   * With one talk the headline already is that talk, so a strip beneath it would print the same
   * words twice. The strip is what a session of several talks needs and a single talk does not.
   */
  it("draws no strip for a session that held a single talk", () => {
    renderLastSession();

    expect(screen.getAllByText(/cutting our p95 in half/i)).toHaveLength(1);
  });

  it("names the other talks without repeating the headline", () => {
    mockQueries({
      lastHeld: aScheduledSession({
        ...HELD,
        sections: [
          aSection({
            slots: [
              aSlot({ id: 1, title: "Cutting our p95 in half" }),
              aSlot({ id: 2, title: "Incident review walkthrough" }),
            ],
          }),
        ],
      }),
    });
    renderLastSession();

    expect(screen.getByText("Incident review walkthrough")).toBeInTheDocument();
    expect(screen.getAllByText(/cutting our p95 in half/i)).toHaveLength(1);
  });

  it("states how many were in the room", () => {
    renderLastSession();

    expect(screen.getByText(/9 in the room/i)).toBeInTheDocument();
  });

  it("offers the recording when one was captured", () => {
    mockQueries({
      lastHeld: aScheduledSession({
        ...HELD,
        recordingUrl: "https://meet.example/rec/10",
      }),
    });
    renderLastSession();

    expect(screen.getByRole("link", { name: /recording/i })).toHaveAttribute(
      "href",
      "https://meet.example/rec/10",
    );
  });

  it("keeps a two-line note as two lines", () => {
    mockQueries({
      lastHeld: aScheduledSession({
        ...HELD,
        notes: "First line.\nSecond line.",
      }),
    });
    renderLastSession();

    expect(screen.getByText(/First line\./).querySelector("br")).not.toBeNull();
  });

  it("renders a formatted note", () => {
    mockQueries({
      lastHeld: aScheduledSession({
        ...HELD,
        notes: "**Shipped** it\n\n- one\n- two",
      }),
    });
    renderLastSession();

    expect(screen.getByText("Shipped").tagName).toBe("STRONG");
    expect(screen.getAllByRole("listitem").length).toBeGreaterThanOrEqual(2);
  });

  /** A greyed-out link to a recording nobody captured is a promise the page cannot keep. */
  it("says nothing about a recording when none was captured", () => {
    renderLastSession();

    expect(screen.queryByText(/recording/i)).not.toBeInTheDocument();
  });

  it("counts what the session left in the Library", () => {
    mockQueries({ resources: [{ id: 1 }, { id: 2 }, { id: 3 }] });
    renderLastSession();

    expect(screen.getByText(/3 resources/i)).toBeInTheDocument();
  });

  /** The one thing here a reader owes rather than merely reads. */
  it("states an open action point of the reader's own ahead of the tally", () => {
    mockQueries({
      actionPoints: [
        {
          id: 4,
          outcome: "OPEN",
          assigneeUserId: "carol",
          title: "Pick an owner",
        },
      ],
    });
    renderLastSession();

    expect(
      screen.getByText(/1 action point assigned to me/i),
    ).toBeInTheDocument();
  });

  it("counts action points plainly when none of them is the reader's", () => {
    mockQueries({
      actionPoints: [
        { id: 4, outcome: "OPEN", assigneeUserId: "bob", title: "Ship it" },
      ],
    });
    renderLastSession();

    expect(screen.getByText(/1 action point open/i)).toBeInTheDocument();
  });

  /** The link counts the session's own points, not the community's backlog: the list call must
   *  carry both the origin session and the open outcome or the count is the whole community's. */
  it("counts the last session's own open points, not the community's", () => {
    mockQueries();
    renderLastSession();

    expect(vi.mocked(useActionItems).mock.calls[0]?.[1]).toMatchObject({
      outcome: "OPEN",
      originSessionId: HELD.id,
    });
  });

  it("renders nothing before the first session was held", () => {
    mockQueries({ lastHeld: null });
    const { container } = renderLastSession();

    expect(container).toBeEmptyDOMElement();
  });

  it("renders nothing rather than a broken section when the read fails", () => {
    vi.mocked(useLastHeldSession).mockReturnValue({
      data: undefined,
      isPending: false,
      isError: true,
    } as never);
    const { container } = renderLastSession();

    expect(container).toBeEmptyDOMElement();
  });
});
