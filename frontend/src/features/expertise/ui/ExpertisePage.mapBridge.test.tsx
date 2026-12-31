import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { beforeEach, expect, test, vi } from "vitest";

import { ExpertisePage } from "@/features/expertise/ui/ExpertisePage";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

// Unlike ExpertisePage.bridge.test.tsx, ExpertiseMapView itself is NOT mocked here: a tag is picked on the real map
// and its panel activates the real ExpertiseMapView.seeWhoKnows, so this test is the one that actually exercises the
// line joining the two views. Only the network-backed leaves on either side are stood in for.
vi.mock("@/features/expertise/api/use-expertise-map", () => ({
  useExpertiseMap: () => ({
    data: {
      topics: ["kafka", "flink"].map((canonicalTag) => ({
        canonicalTag,
        practitionerCount: 1,
        signalCount: 2,
        topHolderShare: 1,
        topHolderName: "Dana Krupa",
        presentedCount: 2,
        contributedCount: 0,
        offeredCount: 0,
        lastActivityAt: "2026-08-01T00:00:00Z",
        openToQuestionsCount: 0,
      })),
      links: [{ a: "flink", b: "kafka", weight: 1 }],
      namedAreas: [],
    },
    isLoading: false,
    isError: false,
  }),
}));
vi.mock("@/features/expertise/api/use-map-contributions", () => ({
  useMapContributions: () => ({
    data: { people: [], items: [], truncated: false },
  }),
}));
vi.mock("@/features/expertise/api/use-expertise-search", () => ({
  useExpertiseSearch: () => ({ data: [], isLoading: false, isError: false }),
}));
vi.mock("@/features/expertise/ui/CommunityKnows", () => ({
  CommunityKnows: () => <div>community knows</div>,
}));
vi.mock("@/features/learning/ui/LearnersBridge", () => ({
  LearnersBridge: () => null,
}));

function LocationProbe() {
  const location = useLocation();
  return <div data-testid="location-search">{location.search}</div>;
}

// A client for the same reason ExpertisePage.bridge.test.tsx holds one: the debounced term mounts
// the real PractitionerList, which queries the standing of everyone it lists.
function renderPage(search: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter
        initialEntries={[`/communities/platform-guild/expertise${search}`]}
      >
        <Routes>
          <Route
            path="/communities/:slug/expertise"
            element={
              <>
                <ExpertisePage />
                <LocationProbe />
              </>
            }
          />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

test("picking a tag on the real map view and activating the bridge lands on the search view with the term seeded and every other param kept", async () => {
  renderPage("?view=map&foo=bar");

  await user.click(screen.getByRole("button", { name: "kafka, 1 person" }));
  await user.click(screen.getByRole("button", { name: "See who knows kafka" }));

  expect(screen.getByRole("searchbox", { name: /who knows/i })).toHaveValue(
    "kafka",
  );

  const params = new URLSearchParams(
    screen.getByTestId("location-search").textContent ?? "",
  );
  expect(params.get("view")).toBe("search");
  expect(params.get("term")).toBe("kafka");
  expect(params.get("foo")).toBe("bar");
});
