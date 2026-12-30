import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import {
  createMemoryRouter,
  MemoryRouter,
  RouterProvider,
} from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useContributionPolicy } from "@/features/community/api/use-contribution-policy";
import { useIsOrganizer } from "@/features/community/api/use-organizer";
import { SchedulePage } from "@/features/events/ui/SchedulePage";

vi.mock("@/features/events/api/use-member-zones", () => ({
  useMemberZones: vi.fn(() => ({ data: undefined })),
}));

vi.mock("@/features/community/api/use-organizer", () => ({
  useIsOrganizer: vi.fn(() => false),
}));
vi.mock("@/features/community/api/use-contribution-policy", () => ({
  useContributionPolicy: vi.fn(() => ({
    canStartSeries: false,
    canEditStructure: false,
    canQueueTopics: false,
    canManageSchedule: false,
  })),
}));
vi.mock("@/features/events/ui/ScheduleTimeline", () => ({
  ScheduleTimeline: ({ slug, header }: { slug: string; header: ReactNode }) => (
    <div data-testid="schedule-timeline" data-slug={slug}>
      {header}
    </div>
  ),
}));
vi.mock("@/features/events/ui/MonthCalendar", () => ({
  MonthCalendar: (props: {
    slug: string;
    onCreateSeries?: unknown;
    onCreateOneOff?: unknown;
    highlightedDate?: unknown;
  }) => (
    <div data-testid="month-calendar" data-slug={props.slug}>
      <span>Mon</span>
    </div>
  ),
}));
vi.mock("@/features/events/ui/OneOffSessionForm", () => ({
  OneOffSessionForm: ({ onSaved }: { slug: string; onSaved: () => void }) => (
    <div data-testid="one-off-form">
      <button type="button" onClick={onSaved}>
        save
      </button>
    </div>
  ),
}));
vi.mock("@/features/events/ui/CalendarSyncChip", () => ({
  CalendarSyncChip: () => null,
}));
vi.mock("@/features/events/ui/SeriesForm", () => ({
  SeriesForm: ({ onSaved }: { slug: string; onSaved: () => void }) => (
    <div data-testid="series-form">
      <button type="button" onClick={onSaved}>
        save-series
      </button>
    </div>
  ),
}));

const mockUseIsOrganizer = vi.mocked(useIsOrganizer);
const mockUseContributionPolicy = vi.mocked(useContributionPolicy);

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  localStorage.clear();
  sessionStorage.clear();
  mockUseIsOrganizer.mockReturnValue(false);
  mockUseContributionPolicy.mockReturnValue({
    canStartSeries: false,
    canEditStructure: false,
    canQueueTopics: false,
    canManageSchedule: false,
  });
});

function renderPage(
  entry:
    | string
    | {
        pathname: string;
        state: unknown;
      } = "/communities/backend-guild/schedule",
) {
  return render(
    <MemoryRouter initialEntries={[entry]}>
      <SchedulePage slug="backend-guild" />
    </MemoryRouter>,
  );
}

async function openNewMenu() {
  await user.click(screen.getByRole("button", { name: "New" }));
}

describe("SchedulePage: new series action", () => {
  it("offers the New series action for someone who can start a series", async () => {
    mockUseIsOrganizer.mockReturnValue(true);
    renderPage();
    await openNewMenu();
    expect(
      screen.getByRole("menuitem", { name: /new series/i }),
    ).toBeInTheDocument();
  });

  it("asks nobody to plan a series who may not start one", () => {
    // when
    renderPage({
      pathname: "/communities/backend-guild/schedule",
      state: { create: "series" },
    });

    // then
    expect(
      screen.queryByRole("dialog", { name: "New series" }),
    ).not.toBeInTheDocument();
  });

  it("forgets the request once read, so a reload or a step back opens nothing", () => {
    // given
    mockUseIsOrganizer.mockReturnValue(true);
    const router = createMemoryRouter(
      [{ path: "*", element: <SchedulePage slug="backend-guild" /> }],
      {
        initialEntries: [
          {
            pathname: "/communities/backend-guild/schedule",
            search: "?view=timeline",
            state: { create: "series" },
          },
        ],
      },
    );

    // when
    render(<RouterProvider router={router} />);

    // then
    expect(
      screen.getByRole("dialog", { name: "New series" }),
    ).toBeInTheDocument();
    expect(router.state.location).toMatchObject({
      pathname: "/communities/backend-guild/schedule",
      search: "?view=timeline",
      state: null,
    });
  });

  it("opens the form at once for whoever was led here to plan the first series", () => {
    // given
    mockUseIsOrganizer.mockReturnValue(true);

    // when
    renderPage({
      pathname: "/communities/backend-guild/schedule",
      state: { create: "series" },
    });

    // then
    expect(
      screen.getByRole("dialog", { name: "New series" }),
    ).toBeInTheDocument();
  });

  it("hides the + New menu for a plain member with curated policy", () => {
    renderPage();
    expect(screen.queryByRole("button", { name: "New" })).toBeNull();
  });

  it("reveals the SeriesForm inside a dialog when the action is selected", async () => {
    mockUseIsOrganizer.mockReturnValue(true);
    renderPage();
    await openNewMenu();
    await user.click(screen.getByRole("menuitem", { name: /new series/i }));
    expect(
      screen.getByRole("dialog", { name: /new series/i }),
    ).toBeInTheDocument();
    expect(screen.getByTestId("series-form")).toBeInTheDocument();
  });

  it("closes the dialog after the SeriesForm saves", async () => {
    mockUseIsOrganizer.mockReturnValue(true);
    renderPage();
    await openNewMenu();
    await user.click(screen.getByRole("menuitem", { name: /new series/i }));
    expect(
      screen.getByRole("dialog", { name: /new series/i }),
    ).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: /^save-series$/i }));
    expect(screen.queryByRole("dialog", { name: /new series/i })).toBeNull();
  });
});
