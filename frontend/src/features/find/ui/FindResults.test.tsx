import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { afterEach, expect, it, vi } from "vitest";

import { FindResults } from "@/features/find/ui/FindResults";
import { jsonResponse } from "@/test/fetch";
import { renderInQueryClient } from "@/test/query-client";

const LIBRARY = "/axonia/communities/guild/artifacts";
const PEOPLE = "/axonia/communities/guild/people";

const page = {
  page: { size: 6, number: 0, totalElements: 1, totalPages: 1 },
  content: [
    {
      id: 7,
      communityId: 3,
      typeId: 1,
      type: "Article",
      title: "Testing in practice",
      description: "",
      url: "https://example.org",
      tags: [],
      contributorUserId: "bob",
      loveCount: 0,
      provenance: null,
      status: "ACTIVE",
      createdAt: "2026-10-01T08:00:00Z",
      updatedAt: "2026-10-01T08:00:00Z",
    },
  ],
};

/** Every read of the search, answered by the last part of its address; the rest is refused. */
function answering(answers: Record<string, unknown>) {
  return vi.spyOn(globalThis, "fetch").mockImplementation((input) => {
    const url = typeof input === "string" ? input : (input as Request).url;
    const answer = Object.entries(answers).find(([path]) => url.includes(path));
    return Promise.resolve(
      answer === undefined
        ? jsonResponse({ status: 500 }, 500)
        : jsonResponse(answer[1]),
    );
  });
}

function show() {
  renderInQueryClient(
    <MemoryRouter>
      <FindResults slug="guild" text="testing" onOpen={vi.fn()} />
    </MemoryRouter>,
  );
}

afterEach(() => vi.restoreAllMocks());

it("says that the search failed instead of finding nothing, and asks again", async () => {
  // given
  const fetch = answering({});
  show();
  expect(
    await screen.findByText("Could not load every result."),
  ).toBeInTheDocument();
  expect(screen.queryByText("Nothing found for testing.")).toBeNull();
  const asked = fetch.mock.calls.length;

  // when
  await userEvent.click(screen.getByRole("button", { name: "Try again" }));

  // then
  await waitFor(() => expect(fetch.mock.calls.length).toBeGreaterThan(asked));
});

it("shows what was found beside what could not be loaded", async () => {
  // given
  answering({ [LIBRARY]: page, [PEOPLE]: [] });

  // when
  show();

  // then
  expect(
    await screen.findByRole("option", { name: "Testing in practice" }),
  ).toBeInTheDocument();
  expect(
    await screen.findByText("Could not load every result."),
  ).toBeInTheDocument();
});
