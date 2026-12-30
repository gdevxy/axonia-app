import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, useLocation } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";

import { FindAction } from "@/features/find/ui/FindAction";
import { ThemeProvider } from "@/theme/ThemeProvider";

const { useFind } = vi.hoisted(() => ({ useFind: vi.fn() }));
vi.mock("@/features/find/api/use-find", () => ({ useFind }));

const hit = (id: string, title: string, to: string) => ({
  id,
  title,
  detail: "Subject",
  to,
  strand: null,
});

beforeEach(() => {
  useFind.mockReturnValue({
    isSearching: false,
    failure: null,
    groups: [
      { title: "Subjects", hits: [hit("s", "Testing", "/subjects/testing")] },
      { title: "Talks", hits: [hit("t", "Test data", "/sessions/4")] },
    ],
  });
});

function Where() {
  return <p>at {useLocation().pathname}</p>;
}

function renderFind() {
  render(
    <ThemeProvider>
      <MemoryRouter>
        <input aria-label="Somewhere else" />
        <FindAction slug="guild" />
        <Where />
      </MemoryRouter>
    </ThemeProvider>,
  );
  return userEvent.setup({ delay: null });
}

it("opens with a key, and the arrow keys and Enter lead to what was found", async () => {
  // given
  const user = renderFind();

  // when
  await user.keyboard("{Control>}k{/Control}");
  await user.type(
    screen.getByRole("searchbox", { name: "Find in this community" }),
    "test",
  );
  await screen.findByRole("option", { name: "Test data" });
  await user.keyboard("{ArrowDown}{ArrowDown}{Enter}");

  // then
  expect(screen.getByText("at /sessions/4")).toBeInTheDocument();
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

it("takes no single key, which speech input would press by accident", async () => {
  // given
  const user = renderFind();

  // when
  await user.keyboard("/");

  // then
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

it("says when nothing was found", async () => {
  // given
  useFind.mockReturnValue({
    isSearching: false,
    failure: null,
    groups: [],
  });
  const user = renderFind();

  // when
  await user.click(screen.getByRole("button", { name: "Find" }));
  await user.type(screen.getByRole("searchbox"), "zz");

  // then
  expect(await screen.findByText("Nothing found for zz.")).toBeInTheDocument();
});
