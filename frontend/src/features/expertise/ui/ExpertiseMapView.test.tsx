import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useExpertiseMap } from "@/features/expertise/api/use-expertise-map";
import { ExpertiseMapView } from "@/features/expertise/ui/ExpertiseMapView";
import { SMALL_MAP } from "@/features/expertise/ui/map/map-fixture";

vi.mock("@/features/expertise/api/use-expertise-map");
vi.mock("@/features/expertise/ui/map/ExpertiseMap", () => ({
  ExpertiseMap: () => <p>the map</p>,
}));

function answer(over: Partial<ReturnType<typeof useExpertiseMap>>) {
  vi.mocked(useExpertiseMap).mockReturnValue({
    data: undefined,
    isLoading: false,
    isError: false,
    ...over,
  } as never);
  render(
    <MemoryRouter>
      <ExpertiseMapView />
    </MemoryRouter>,
  );
}

describe("ExpertiseMapView", () => {
  beforeEach(() => vi.clearAllMocks());

  it("draws the map once there is something on it", () => {
    answer({ data: SMALL_MAP });

    expect(screen.getByText("the map")).toBeInTheDocument();
  });

  it("says that the map is loading, and that it could not be", () => {
    answer({ isLoading: true });
    expect(screen.getByText("Loading the map…")).toBeInTheDocument();

    answer({ isError: true });
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the map.",
    );
  });

  it("says what will fill it while nothing was shared", () => {
    answer({ data: { ...SMALL_MAP, topics: [] } });

    expect(screen.getByText("Nothing shared yet")).toBeInTheDocument();
    expect(screen.queryByText("the map")).not.toBeInTheDocument();
  });
});
