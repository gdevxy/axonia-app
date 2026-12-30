import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useSession } from "@/features/events/api/use-session";
import { SessionDetailPage } from "@/features/events/ui/SessionDetailPage";
import { useEventActions } from "@/features/events/ui/useEventActions";
import { ApiError } from "@/lib/api-client";

vi.mock("@/features/events/api/use-session");
vi.mock("@/features/events/ui/useEventActions");
vi.mock("@/features/community/ui/community-chrome", () => ({
  useCommunityCrumbs: vi.fn(),
}));
vi.mock("@/features/events/ui/use-thread-light", () => ({
  useThreadLight: () => new Map(),
}));
vi.mock("@/features/events/api/use-session-feedback", () => ({
  useFeedbackSectionShows: () => false,
}));

function renderUnread(read: object) {
  vi.mocked(useSession).mockReturnValue({
    data: undefined,
    error: null,
    errorUpdateCount: 0,
    isFetching: false,
    refetch: vi.fn(),
    ...read,
  } as never);
  render(
    <MemoryRouter>
      <SessionDetailPage slug="backend-guild" />
    </MemoryRouter>,
  );
}

beforeEach(() => {
  vi.mocked(useEventActions).mockReturnValue({} as never);
});

describe("a session that is not there to show", () => {
  it("says it is on its way", () => {
    // when
    renderUnread({});

    // then
    expect(screen.getByText("Loading…")).toBeInTheDocument();
  });

  it("says a session is not there when nothing answers to its address", () => {
    // when
    renderUnread({
      error: new ApiError(404, "Not found"),
      errorUpdateCount: 1,
    });

    // then
    expect(screen.getByText("Session not found")).toBeInTheDocument();
  });

  it("offers another try when the session could not be loaded", () => {
    // when
    renderUnread({ error: new ApiError(500, "Down"), errorUpdateCount: 1 });

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load this session.",
    );
    expect(screen.getByRole("button", { name: "Try again" })).toBeEnabled();
  });
});
