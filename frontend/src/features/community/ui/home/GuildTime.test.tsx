import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { useIsOrganizer } from "@/features/community/api/use-organizer";
import { stubFetchRoutes } from "@/test/fetch-routes";
import {
  homeRoutes,
  NEXT,
  PAST,
  renderGuildTime,
} from "@/test/guild-home-view";
import {
  aScheduledSession,
  aScheduleEntry,
  aSection,
  aSlot,
} from "@/test/session-fixture";

vi.mock("@/features/community/api/use-organizer");

const GUILD = "/axonia/communities/guild";
const user = userEvent.setup({ delay: null });

const heading = (name: string) =>
  screen.findByRole("heading", { level: 1, name });

beforeEach(() => {
  vi.mocked(useIsOrganizer).mockReturnValue(false);
});

afterEach(() => {
  vi.restoreAllMocks();
  window.history.replaceState(null, "", "/");
});

describe("a guild's home, at its next session", () => {
  it("opens on what comes next, with its talks and who gives them", async () => {
    // given
    stubFetchRoutes(homeRoutes());

    // when
    const store = renderGuildTime();

    // then
    expect(await heading("Fast lists")).toBeInTheDocument();
    const talks = within(screen.getByRole("list", { name: "Talks" }));
    expect(await talks.findByText("Bob Stone")).toBeInTheDocument();
    expect(talks.getByText("Free place")).toBeInTheDocument();
    await waitFor(() =>
      expect(store.scene()).toMatchObject({
        view: { kind: "near", column: 1 },
      }),
    );
  });

  it("names the guild and how many it counts", async () => {
    // given
    stubFetchRoutes(homeRoutes());

    // when
    renderGuildTime();

    // then
    expect(await screen.findByText("Frontend guild")).toBeInTheDocument();
    expect(screen.getByText("3 members")).toBeInTheDocument();
  });

  it("takes a free place in one press and asks for the title of the talk", async () => {
    // given
    let taken = false;
    const mine = aScheduledSession({
      ...NEXT,
      sections: [
        aSection({
          id: 5,
          slots: [aSlot({ id: 22, title: null, presenterUserIds: ["me"] })],
        }),
      ],
    });
    const fetchSpy = stubFetchRoutes({
      ...homeRoutes(),
      "/axonia/sessions/2": () => (taken ? mine : NEXT),
      "POST /axonia/sessions/2/sections/5/slots/22/presenters/me": () => {
        taken = true;
        return mine;
      },
    });
    renderGuildTime();

    // when
    await user.click(
      await screen.findByRole("button", { name: "Take it: Free place" }),
    );

    // then
    expect(
      await screen.findByRole("dialog", { name: "Edit talk" }),
    ).toBeInTheDocument();
    expect(fetchSpy).toHaveBeenCalledWith(
      expect.stringContaining("/slots/22/presenters/me"),
      expect.objectContaining({ method: "POST" }),
    );
  });

  it("offers to fill a place only to whoever may manage the schedule", async () => {
    // given
    stubFetchRoutes(homeRoutes());
    vi.mocked(useIsOrganizer).mockReturnValue(true);
    renderGuildTime();

    // when
    await user.click(
      await screen.findByRole("button", { name: "Fill it: Free place" }),
    );

    // then
    expect(
      screen.getByRole("button", { name: "Fill it: Free place" }),
    ).toHaveAttribute("aria-expanded", "true");
  });

  it("offers no filling to a plain member", async () => {
    // given
    stubFetchRoutes(homeRoutes());

    // when
    renderGuildTime();

    // then
    await screen.findByRole("button", { name: "Take it: Free place" });
    expect(
      screen.queryByRole("button", { name: "Fill it: Free place" }),
    ).not.toBeInTheDocument();
  });

  it("opens the dialog that adds a talk to the session", async () => {
    // given
    stubFetchRoutes(homeRoutes());
    renderGuildTime();

    // when
    await user.click(await screen.findByRole("button", { name: "Add a talk" }));

    // then
    expect(
      await screen.findByRole("dialog", { name: "Add a talk" }),
    ).toBeInTheDocument();
  });

  it("asks which part a talk belongs to when the session has several", async () => {
    // given
    const parts = aScheduledSession({
      ...NEXT,
      sections: [
        aSection({ id: 5, sectionType: "Deep dive", slots: [] }),
        aSection({ id: 6, sectionType: "Lightning talks", slots: [] }),
      ],
    });
    stubFetchRoutes(homeRoutes([PAST, parts]));
    renderGuildTime();

    // when
    await user.click(await screen.findByRole("button", { name: "Add a talk" }));
    await user.click(
      await screen.findByRole("menuitem", { name: "Lightning talks" }),
    );

    // then
    expect(
      await screen.findByRole("dialog", { name: "Add a talk" }),
    ).toBeInTheDocument();
  });

  it("lists what the guild asked to hear", async () => {
    // given
    const topic = {
      id: 1,
      communityId: 1,
      kind: "REQUEST",
      title: "Server components",
      description: "",
      tags: [],
      proposerUserId: "bob",
      proposerDisplayName: "Bob Stone",
      voteCount: 1,
      hasVoted: false,
      canEdit: false,
      canDelete: false,
      status: "PROPOSED",
      createdAt: "2026-01-01T10:00:00Z",
      updatedAt: "2026-01-01T10:00:00Z",
    };
    stubFetchRoutes({
      ...homeRoutes(),
      [`${GUILD}/topics`]: {
        content: [topic],
        page: { number: 0, size: 3, totalElements: 1, totalPages: 1 },
      },
    });

    // when
    renderGuildTime();

    // then
    expect(
      await screen.findByRole("link", { name: "Asked for" }),
    ).toHaveAttribute("href", "/communities/guild/backlog");
    expect(screen.getByText(/Server components/)).toBeInTheDocument();
  });
});

describe("a guild with nothing planned", () => {
  const ghost = aScheduleEntry({
    virtual: true,
    sessionId: null,
    displayTitle: "Frontend guild meets",
    scheduledAt: "2099-05-10T10:00:00Z",
    occurrenceDate: "2099-05-10",
  });

  it("stands at the next date of its series and opens it for sign-up on the spot", async () => {
    // given
    const fetchSpy = stubFetchRoutes({
      ...homeRoutes([PAST]),
      [`${GUILD}/schedule`]: [ghost],
    });
    renderGuildTime();

    // when
    expect(await heading("Frontend guild meets")).toBeInTheDocument();
    expect(screen.getByText("No talk is planned yet.")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Look inside" })).toHaveAttribute(
      "href",
      "/communities/guild/series/1/occurrences/2099-05-10",
    );
    await user.click(screen.getByRole("button", { name: "Open for sign-up" }));

    // then
    await waitFor(() =>
      expect(
        fetchSpy.mock.calls.some(([, init]) => init?.method === "POST"),
      ).toBe(true),
    );
  });

  it("shows whoever may plan the one first step", async () => {
    // given
    stubFetchRoutes(homeRoutes([]));
    vi.mocked(useIsOrganizer).mockReturnValue(true);

    // when
    const store = renderGuildTime();

    // then
    expect(
      await screen.findByRole("link", { name: "Schedule a session" }),
    ).toHaveAttribute("href", "/communities/guild/schedule");
    expect(store.scene()?.view).toEqual({ kind: "ring" });
  });

  it("points a member to the subjects that can be asked for", async () => {
    // given
    stubFetchRoutes(homeRoutes([]));

    // when
    renderGuildTime();

    // then
    expect(
      await screen.findByRole("link", { name: "Ask for a subject" }),
    ).toHaveAttribute("href", "/communities/guild/backlog");
  });

  it("says when the sessions could not be loaded", async () => {
    // given
    stubFetchRoutes({
      ...homeRoutes(),
      [`${GUILD}/strands`]: () => new Response("{}", { status: 500 }),
    });

    // when
    renderGuildTime();

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load the sessions.",
    );
  });
});
