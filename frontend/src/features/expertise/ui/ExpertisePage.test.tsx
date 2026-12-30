import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, expect, it, vi } from "vitest";

import { NerveStore } from "@/components/nerve/nerve-store";
import { NerveContext } from "@/components/nerve/use-nerve";
import { ExpertisePage } from "@/features/expertise/ui/ExpertisePage";

vi.mock("@/features/expertise/ui/ExpertiseSearchView", () => ({
  ExpertiseSearchView: () => <div>search view</div>,
}));
vi.mock("@/features/expertise/ui/ExpertiseMapView", () => ({
  ExpertiseMapView: () => <div>map view</div>,
}));
vi.mock("@/features/expertise/ui/subjects/SubjectsView", () => ({
  SubjectsView: () => <div>subjects view</div>,
}));

afterEach(() => vi.restoreAllMocks());

function renderPage(search = "", store = new NerveStore()) {
  return render(
    <NerveContext value={store}>
      <MemoryRouter
        initialEntries={[`/communities/platform-guild/expertise${search}`]}
      >
        <Routes>
          <Route
            path="/communities/:slug/expertise"
            element={<ExpertisePage />}
          />
        </Routes>
      </MemoryRouter>
    </NerveContext>,
  );
}

it.each([
  ["", "subjects view"],
  ["?view=search", "search view"],
  ["?view=map", "map view"],
  ["?term=kafka", "search view"],
  ["?view=map&term=kafka", "map view"],
  ["?view=nonsense", "subjects view"],
])("opens %s on the %s", (search, view) => {
  // when
  renderPage(search);

  // then
  expect(screen.getByText(view)).toBeInTheDocument();
});

it("puts the nerve to sleep only while the map draws", () => {
  // given
  const store = new NerveStore();
  const rest = vi.spyOn(store, "rest");

  // when
  const { unmount } = renderPage("?view=map", store);

  // then
  expect(rest).toHaveBeenLastCalledWith(true);

  // when
  unmount();

  // then
  expect(rest).toHaveBeenLastCalledWith(false);
});

it("lets the map fill the page, so its left edge stays under the row of places", () => {
  // when
  renderPage("?view=map");

  // then
  expect(
    screen.getByText("map view").closest("section")?.className,
  ).not.toMatch(/max-w-|mx-auto/);
});
