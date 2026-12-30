import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { SubjectPage } from "@/features/expertise/ui/subjects/SubjectPage";
import { jsonResponse, urlOf } from "@/test/fetch";
import { inQueryClient } from "@/test/query-client";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("@/features/strands/api/use-guild-nerve", () => ({
  useGuildNerve: vi.fn(),
}));
vi.mock("@/features/community/ui/community-chrome", () => ({
  useCommunityCrumbs: vi.fn(),
}));
vi.mock("@/components/patterns/MemberAvatar", () => ({
  MemberAvatar: () => null,
}));

const AT = "2026-11-03T10:00:00Z";
const STRANDS = "/axonia/communities/guild/strands";
const CONTRIBUTIONS = "/axonia/communities/guild/expertise/map/contributions";
const OPEN_AREAS = "/axonia/communities/guild/expertise/open";
const ADA = { userId: "a", displayName: "Ada Fischer", avatarUrl: null };

const evidence = (sourceType: string, sourceId: number, label: string) => ({
  signalId: sourceId,
  canonicalTag: "kafka",
  userId: "a",
  reach: null,
  evidence: {
    signalType: sourceType === "SLOT" ? "PRESENTED" : "CONTRIBUTED",
    sourceType,
    sourceId,
    label,
    sessionId: sourceType === "SLOT" ? 7 : null,
    communitySlug: null,
    occurredAt: AT,
    typeLabel: null,
    typeIcon: null,
    typeAccentColor: null,
  },
});

type Answer = () => Promise<Response>;
const json =
  (body: unknown, status = 200): Answer =>
  () =>
    Promise.resolve(jsonResponse(body, status));
const FAILS = json({}, 500);
const NEVER: Answer = () => new Promise(() => {});

let answers: Record<string, Answer>;

beforeEach(() => {
  answers = {
    [STRANDS]: json({
      named: true,
      strands: [
        { key: "area:3", name: "Events", talks: 1, lastAt: AT },
        { key: "rest", name: "Everything else", talks: 1, lastAt: AT },
      ],
      matching: { subjects: [["kafka"]], aliases: {} },
      sessions: [
        {
          id: 7,
          title: "Autumn meeting",
          at: AT,
          seriesTimeZone: null,
          state: "HELD",
          talks: [
            { strand: 0, count: 1 },
            { strand: 1, count: 1 },
          ],
        },
      ],
    }),
    [CONTRIBUTIONS]: json({
      people: [ADA],
      items: [
        evidence("SLOT", 1, "Kafka without tears"),
        evidence("ARTIFACT", 2, "Event notes"),
      ],
      truncated: false,
    }),
    [OPEN_AREAS]: json([]),
  };
  vi.spyOn(globalThis, "fetch").mockImplementation((input) => {
    const { pathname } = new URL(urlOf(input), "http://localhost");
    return (answers[pathname] ?? json({}, 404))();
  });
});
afterEach(() => vi.restoreAllMocks());

async function renderSubject(key = "area%3A3") {
  render(
    <ThemeProvider>
      <MemoryRouter
        initialEntries={[`/communities/guild/expertise/subjects/${key}`]}
      >
        <Routes>
          <Route
            path="/communities/:slug/expertise/subjects/:subjectKey"
            element={<SubjectPage />}
          />
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
    inQueryClient(),
  );
  await screen.findByRole("heading", { level: 1 });
}

function expectNoFalseSilence() {
  expect(screen.queryByText("Nobody has spoken about it yet.")).toBeNull();
  expect(screen.queryByText("Nothing captured yet.")).toBeNull();
}

describe("a subject whose reads have not answered", () => {
  it("claims nothing about people and resources while the contributions load", async () => {
    // given
    answers[CONTRIBUTIONS] = NEVER;

    // when
    await renderSubject();

    // then
    expectNoFalseSilence();
    expect(screen.getAllByRole("status", { name: "Loading" })).toHaveLength(2);
  });

  it("says the contributions failed, and shows them once they are asked again", async () => {
    // given
    const working = answers[CONTRIBUTIONS] ?? NEVER;
    answers[CONTRIBUTIONS] = FAILS;
    await renderSubject();
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load the talks, people and resources of this subject.",
    );
    expectNoFalseSilence();

    // when
    answers[CONTRIBUTIONS] = working;
    const user = userEvent.setup({ delay: null });
    await user.click(screen.getByRole("button", { name: "Try again" }));

    // then
    expect(await screen.findByText("Kafka without tears")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Event notes" })).toBeVisible();
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("keeps the speakers and says who takes questions is unknown when that read failed", async () => {
    // given
    answers[OPEN_AREAS] = FAILS;

    // when
    await renderSubject();

    // then
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Could not load who takes questions.",
    );
    expect(
      await screen.findByRole("link", { name: /^Ada Fischer/ }),
    ).toBeInTheDocument();
    expect(screen.queryByText(/1 person/)).toBeNull();
  });

  it("does not say nobody spoke while who takes questions is on its way", async () => {
    // given
    answers[OPEN_AREAS] = NEVER;
    answers[CONTRIBUTIONS] = json({ people: [], items: [], truncated: false });

    // when
    await renderSubject();

    // then
    expect(await screen.findByText("Nothing captured yet.")).toBeVisible();
    expect(screen.queryByText("Nobody has spoken about it yet.")).toBeNull();
  });

  it("says nobody spoke once both reads found nobody", async () => {
    // given
    answers[CONTRIBUTIONS] = json({ people: [], items: [], truncated: false });

    // when
    await renderSubject();

    // then
    expect(
      await screen.findByText("Nobody has spoken about it yet."),
    ).toBeInTheDocument();
  });
});

describe("everything else", () => {
  it("shows its talks and leaves out the people and resources nobody can tell", async () => {
    // given
    answers[CONTRIBUTIONS] = FAILS;

    // when
    await renderSubject("rest");

    // then
    expect(await screen.findByText("Autumn meeting")).toBeInTheDocument();
    await waitFor(() =>
      expect(screen.queryByRole("status", { name: "Loading" })).toBeNull(),
    );
    expectNoFalseSilence();
    expect(screen.queryByRole("alert")).toBeNull();
    expect(screen.queryByRole("complementary")).toBeNull();
  });
});

it("dates a talk on the clock of its series, New Year included", async () => {
  // given - 1 January in Zurich, still 31 December where the reader is
  answers[STRANDS] = json({
    named: true,
    strands: [{ key: "area:3", name: "Events", talks: 1, lastAt: AT }],
    matching: { subjects: [["kafka"]], aliases: {} },
    sessions: [
      {
        id: 7,
        title: null,
        at: "2026-12-31T23:30:00Z",
        seriesTimeZone: "Europe/Zurich",
        state: "PLANNED",
        talks: [{ strand: 0, count: 1 }],
      },
    ],
  });

  // when
  await renderSubject();

  // then
  expect(await screen.findByText("1 January")).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "2027" })).toBeInTheDocument();
});

it("sets the line under the name on the ground the subject names have", async () => {
  // when
  await renderSubject();

  // then
  expect(await screen.findByText(/^1 talk, /)).toHaveClass("bg-background/90");
});

it("marks a past session nobody closed, which the held talks above leave out", async () => {
  // given
  answers[STRANDS] = json({
    named: true,
    strands: [{ key: "area:3", name: "Events", talks: 0, lastAt: null }],
    matching: { subjects: [["kafka"]], aliases: {} },
    sessions: [
      {
        id: 7,
        title: null,
        at: AT,
        seriesTimeZone: null,
        state: "AWAITING",
        talks: [{ strand: 0, count: 1 }],
      },
    ],
  });

  // when
  await renderSubject();

  // then
  expect(await screen.findByText("Not closed yet")).toBeInTheDocument();
  expect(screen.getByText(/^no talk held yet/)).toBeInTheDocument();
});
