import { screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";

import { useOpenDoors } from "@/features/expertise/api/use-open-doors";
import { SubjectsView } from "@/features/expertise/ui/subjects/SubjectsView";
import { useStrands } from "@/features/strands/api/use-strands";
import type { ThreadedSession } from "@/features/strands/domain/strands";
import { hasFastWebGl2 } from "@/lib/webgl-support";
import { renderInQueryClient } from "@/test/query-client";
import { memberFace } from "@/test/wanted-area";
import { ThemeProvider } from "@/theme/ThemeProvider";

vi.mock("@/lib/webgl-support", () => ({ hasFastWebGl2: vi.fn() }));
vi.mock("@/features/strands/api/use-guild-nerve", () => ({
  useGuildNerve: vi.fn(),
}));
vi.mock("@/features/strands/api/use-strands", () => ({ useStrands: vi.fn() }));
vi.mock("@/features/expertise/api/use-open-doors", () => ({
  useOpenDoors: vi.fn(),
}));
vi.mock("@/features/expertise/ui/OpenDoorsShelf", () => ({
  OpenDoorsShelf: () => null,
}));

type State = ThreadedSession["state"];
const AT = "2026-11-03T10:00:00Z";

function showSubjects(states: readonly State[]) {
  vi.mocked(useStrands).mockReturnValue({
    data: {
      named: true,
      strands: [{ key: "area:3", name: "Events", talks: 1, lastAt: AT }],
      matching: { subjects: [["kafka"]], aliases: {} },
      sessions: states.map((state, id) => ({
        id,
        title: null,
        at: AT,
        seriesTimeZone: null,
        state,
        talks: [{ strand: 0, count: 1 }],
      })),
    },
  } as never);
  renderInQueryClient(
    <ThemeProvider>
      <MemoryRouter>
        <SubjectsView />
      </MemoryRouter>
    </ThemeProvider>,
  );
}

function openAreas(...peoplePerArea: readonly (readonly string[])[]) {
  vi.mocked(useOpenDoors).mockReturnValue({
    data: peoplePerArea.map((people, area) => ({
      canonicalTag: `area-${area}`,
      latestDeclaredAt: AT,
      people: people.map((userId) => ({
        ...memberFace(userId),
        declaredAt: AT,
      })),
    })),
  } as never);
}

beforeEach(() => {
  vi.mocked(hasFastWebGl2).mockReturnValue(false);
  openAreas();
});

it.each([
  ["nobody takes questions", [], "More"],
  ["one person does", [["ana"], ["ana"]], "1 person takes questions"],
  ["several do", [["ana", "theo"], ["ana"]], "2 people take questions"],
])("says what waits below the strands when %s", (_, areas, name) => {
  // given
  openAreas(...areas);

  // when
  showSubjects(["HELD"]);

  // then
  expect(screen.getByRole("button", { name })).toHaveTextContent(name);
});

it.each<[string, State[], string]>([
  [
    "all closed",
    ["HELD", "HELD", "HELD", "PLANNED"],
    "1 subject, 3 sessions held",
  ],
  [
    "some not closed",
    ["HELD", "AWAITING", "HELD", "AWAITING"],
    "1 subject, 2 sessions held, 2 not closed yet",
  ],
  [
    "none closed",
    ["AWAITING", "AWAITING"],
    "1 subject, 2 sessions not closed yet",
  ],
  ["none past", ["PLANNED"], "1 subject, no session held yet"],
])("counts a session as held only once closed: %s", (_, states, title) => {
  // when
  showSubjects(states);

  // then
  expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(title);
});

it.each([
  ["strands", true, /^Thick while talked about/],
  ["list", false, /^Each subject with its number of talks/],
])("explains what is on show: the %s", (_, drawable, sentence) => {
  // given
  vi.mocked(hasFastWebGl2).mockReturnValue(drawable);

  // when
  showSubjects(["HELD"]);

  // then
  expect(screen.getAllByText(/^(Thick while|Each subject)/)).toHaveLength(1);
  expect(screen.getByText(sentence)).toBeInTheDocument();
});
