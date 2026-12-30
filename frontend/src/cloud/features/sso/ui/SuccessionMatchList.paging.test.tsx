import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ComponentProps } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { SuccessionLink } from "@/cloud/features/sso/domain/connection-succession";
import {
  LINK_PAGE_SIZE,
  linkPage,
  manyLinks,
} from "@/cloud/features/sso/domain/succession-link.test-helpers";
import { SuccessionMatchList } from "@/cloud/features/sso/ui/SuccessionMatchList";

const { undo, links } = vi.hoisted(() => ({
  undo: vi.fn(),
  links: vi.fn(),
}));

// Forwards its arguments, unlike the sibling suite's mock: what this one holds is the request the
// panel makes, not the rows it draws.
vi.mock("@/cloud/features/sso/api/use-succession", () => ({
  useUndoSuccessionLink: () => ({ mutate: undo, isPending: false }),
  useSuccessionLinks: (
    connectionId: number,
    params: { q: string; page: number },
  ) => links(connectionId, params) as never,
}));

const SEARCH = { name: /search matches/i };

function loaded(content: readonly SuccessionLink[], totalElements: number) {
  links.mockReturnValue({
    data: linkPage(content, totalElements),
    isPending: false,
    isError: false,
  });
}

/** Answers whichever page is asked for out of one total, so the last page holds what is left. */
function serving(total: number) {
  links.mockImplementation(
    (_id: number, params: { q: string; page: number }) => {
      const left = Math.max(0, total - params.page * LINK_PAGE_SIZE);
      return {
        data: linkPage(
          manyLinks(Math.min(LINK_PAGE_SIZE, left)),
          total,
          params.page,
        ),
        isPending: false,
        isError: false,
      };
    },
  );
}

function renderList(
  overrides: Partial<ComponentProps<typeof SuccessionMatchList>> = {},
) {
  render(
    <SuccessionMatchList
      connectionId={3}
      canWrite
      matchesPurged={false}
      matchedCount={412}
      {...overrides}
    />,
  );
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
});

describe("SuccessionMatchList paging", () => {
  it("heads the list with the whole succession, not the page on screen", () => {
    loaded(manyLinks(LINK_PAGE_SIZE), 412);

    renderList();

    expect(screen.getByText("Matched members (412)")).toBeVisible();
  });

  it("pages a migration nobody would scroll", async () => {
    loaded(manyLinks(LINK_PAGE_SIZE), 412);

    renderList();
    await user.click(screen.getByRole("button", { name: "Next" }));

    expect(links).toHaveBeenLastCalledWith(3, { q: "", page: 1 });
  });

  it("asks the server for a search rather than filtering a page", async () => {
    loaded(manyLinks(LINK_PAGE_SIZE), 412);

    renderList();
    await user.type(screen.getByRole("searchbox", SEARCH), "okafor");

    expect(links).toHaveBeenLastCalledWith(3, { q: "okafor", page: 0 });
  });

  // Page 3 of everyone is almost never a page of Okafor, and an out-of-range page answers empty,
  // which reads as "nobody matched" rather than "past the end".
  it("re-pages from the start when the search narrows", async () => {
    loaded(manyLinks(LINK_PAGE_SIZE), 412);

    renderList();
    await user.click(screen.getByRole("button", { name: "Next" }));
    await user.type(screen.getByRole("searchbox", SEARCH), "o");

    expect(links).toHaveBeenLastCalledWith(3, { q: "o", page: 0 });
  });

  // Forty-one matches is three pages, the last of them one row. Undoing that row leaves the reader
  // past the end of a now-shorter list, on a page answering empty beside a heading of forty-one
  // and a pager reading "Page 3 of 2".
  it("falls back a page when an undo takes the last row off the one being read", async () => {
    serving(41);
    undo.mockImplementation(
      (_args: unknown, handlers: { onSuccess: () => void }) => {
        serving(40);
        handlers.onSuccess();
      },
    );

    renderList({ matchedCount: 41 });
    await user.click(screen.getByRole("button", { name: "Next" }));
    await user.click(screen.getByRole("button", { name: "Next" }));
    expect(links).toHaveBeenLastCalledWith(3, { q: "", page: 2 });

    await user.click(screen.getByRole("button", { name: /^Undo member/ }));
    await user.click(screen.getByRole("button", { name: "Undo" }));

    expect(links).toHaveBeenLastCalledWith(3, { q: "", page: 1 });
    expect(screen.getByText(/page 2 of 2/i)).toBeVisible();
    expect(screen.queryByText(/no member has been matched/i)).toBeNull();
  });

  // The connection's own count is the total of everyone, which is the one number a running search
  // must not be headed with: it would name a total the rows below it do not add up to.
  it("drops the count rather than keeping the whole total while a search runs", async () => {
    loaded(manyLinks(LINK_PAGE_SIZE), 412);

    renderList();
    links.mockReturnValue({ data: undefined, isPending: true, isError: false });
    await user.type(screen.getByRole("searchbox", SEARCH), "o");

    expect(screen.getByText("Matched members")).toBeVisible();
    expect(screen.queryByText(/Matched members \(/)).toBeNull();
  });

  it("says a search found nobody rather than that nobody matched", async () => {
    loaded(manyLinks(LINK_PAGE_SIZE), 412);

    renderList();
    loaded([], 0);
    await user.type(screen.getByRole("searchbox", SEARCH), "zzz");

    expect(screen.getByText(/no member matches that search/i)).toBeVisible();
    expect(screen.queryByText(/no member has been matched/i)).toBeNull();
  });

  // The sweep deletes the rows and keeps the count, so the headline has to come off the connection:
  // read off an emptied page it would fall to zero and say that nobody had ever matched.
  it("says the record is gone rather than that nobody matched", () => {
    loaded([], 0);

    renderList({ matchesPurged: true });

    expect(screen.getByText("Matched members (412)")).toBeVisible();
    expect(screen.getByText(/no longer kept/i)).toBeVisible();
    expect(screen.queryByRole("searchbox")).not.toBeInTheDocument();
    expect(screen.queryByRole("listitem")).not.toBeInTheDocument();
  });

  // Both are true of a succession that matched nobody and was then swept. The one an administrator
  // came to find out is that nobody matched, not that a list of nobody is no longer kept.
  it("says nobody matched rather than that an empty record is gone", () => {
    loaded([], 0);

    renderList({ matchesPurged: true, matchedCount: 0 });

    expect(screen.getByText("Matched members (0)")).toBeVisible();
    expect(screen.getByText(/no member has been matched/i)).toBeVisible();
    expect(screen.queryByText(/no longer kept/i)).toBeNull();
  });

  it("does not read a list the sweep has deleted", () => {
    loaded([], 0);

    renderList({ matchesPurged: true });

    expect(links).not.toHaveBeenCalled();
  });
});
