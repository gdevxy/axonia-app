import { fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { expect, it, vi } from "vitest";

import { NerveStore } from "@/components/nerve/nerve-store";
import { NerveContext } from "@/components/nerve/use-nerve";
import { SubjectPage } from "@/features/expertise/ui/subjects/SubjectPage";
import { ThemeProvider } from "@/theme/ThemeProvider";

const AT = new Date(Date.now() - 864e5).toISOString();
const past = vi.hoisted(() => ({ sessions: 0 }));

vi.mock("@/features/strands/api/use-guild-nerve", () => ({
  useGuildNerve: vi.fn(),
}));
vi.mock("@/features/community/ui/community-chrome", () => ({
  useCommunityCrumbs: vi.fn(),
}));
vi.mock("@/features/strands/api/use-strands", () => ({
  useStrands: () => ({
    data: {
      named: true,
      strands: [{ key: "area:3", name: "Events", talks: 2, lastAt: AT }],
      matching: { subjects: [["kafka"]], aliases: {} },
      sessions: [
        ...Array.from({ length: past.sessions }, (_, index) => ({
          id: 1000 + index,
          title: null,
          at: AT,
          state: "HELD",
          talks: [],
        })),
        {
          id: 7,
          title: null,
          at: AT,
          state: "HELD",
          talks: [{ strand: 0, count: 2 }],
        },
      ],
    },
  }),
}));
vi.mock("@/features/expertise/api/use-map-contributions", () => ({
  useMapContributions: () => ({
    isPending: false,
    data: {
      truncated: false,
      people: [{ userId: "a", displayName: "Ada Fischer", avatarUrl: null }],
      items: [
        {
          canonicalTag: "kafka",
          userId: "a",
          evidence: {
            sourceType: "SLOT",
            sourceId: 1,
            label: "Kafka without tears",
            sessionId: 7,
            occurredAt: AT,
          },
        },
      ],
    },
  }),
}));
vi.mock("@/features/expertise/api/use-open-doors", () => ({
  useOpenDoors: () => ({ data: [] }),
}));
vi.mock("@/features/learning/api/use-learning", () => ({
  useLearningPage: () => ({
    data: { wanted: [{ tag: "kafka", learners: 3, canBeAsked: 1 }] },
  }),
}));
vi.mock("@/components/patterns/MemberAvatar", () => ({
  MemberAvatar: () => null,
}));

function renderAt(key: string) {
  const store = new NerveStore();
  render(
    <ThemeProvider>
      <NerveContext value={store}>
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
      </NerveContext>
    </ThemeProvider>,
  );
  return store;
}

it("shows a subject's talks, who knows about it and who wants to learn it", () => {
  // when
  renderAt("area%3A3");

  // then
  expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent("Events");
  expect(
    screen.getByRole("link", { name: /Kafka without tears/ }),
  ).toHaveAttribute("href", "/communities/guild/sessions/7");
  expect(screen.getByText("1 more talk")).toBeInTheDocument();
  const aside = within(screen.getByRole("complementary"));
  expect(aside.getByRole("link", { name: /Ada Fischer/ })).toHaveAttribute(
    "href",
    "/communities/guild/expertise?view=search&term=kafka",
  );
  expect(aside.getByText("3 people")).toBeInTheDocument();
  expect(aside.getByText("Nothing captured yet.")).toBeInTheDocument();
});

it("leads back to the subjects from an address that names none", () => {
  // when
  renderAt("area%3A99");

  // then
  expect(
    screen.getByRole("heading", { name: "Page not found" }),
  ).toBeInTheDocument();
});

it("lights the session pointed at where it is drawn, with older ones folded together", () => {
  // given
  past.sessions = 299;
  const flash = vi.spyOn(renderAt("area%3A3"), "flash");

  // when
  fireEvent.focus(screen.getByRole("link", { name: /Kafka without tears/ }));

  // then
  expect(flash).toHaveBeenCalledWith(149, 0);
  past.sessions = 0;
});
