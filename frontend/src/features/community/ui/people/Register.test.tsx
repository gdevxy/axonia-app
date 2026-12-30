import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it, vi } from "vitest";

import type { GuildPerson } from "@/features/community/domain/people";
import { Register } from "@/features/community/ui/people/Register";

vi.mock("@/auth/current-user", () => ({ currentUserId: () => "nobody" }));

const LONG_AGO = "2020-01-01T00:00:00Z";
const STRANDS = [
  { key: "tag:react", name: "React", talks: 4, lastAt: LONG_AGO },
  { key: "tag:testing", name: "Testing", talks: 2, lastAt: LONG_AGO },
];

const person = (
  name: string,
  subjects: readonly number[] = [],
): GuildPerson => ({
  userId: name,
  name,
  avatarUrl: null,
  status: "PRESENT",
  unit: "",
  role: "MEMBER",
  joinedAt: LONG_AGO,
  subjects,
  openOn: [],
});

const ada = person("Ada Moreau", [0, 1]);
const bo = person("Bo Lind");

function renderRegister(
  people: readonly GuildPerson[] = [ada, bo],
  lately: ReadonlySet<GuildPerson> = new Set(),
) {
  render(
    <MemoryRouter>
      <Register slug="ring" people={people} strands={STRANDS} lately={lately} />
    </MemoryRouter>,
  );
}

const entryOf = (name: string) =>
  screen.getByText(name).closest("li") as HTMLElement;

describe("Register", () => {
  it("puts a long list under letters", () => {
    // when
    renderRegister(
      Array.from({ length: 41 }, (_, at) =>
        person(`${at < 20 ? "Ada" : "Bo"} ${at}`),
      ),
    );

    // then
    expect(
      screen
        .getAllByRole("heading", { level: 3 })
        .map((heading) => heading.textContent),
    ).toEqual(["A", "B"]);
  });

  it("says who joined this month, in their own place", () => {
    // when
    renderRegister([ada, bo], new Set([bo]));

    // then
    expect(
      within(entryOf("Bo Lind")).getByText("New this month"),
    ).toBeVisible();
    expect(
      within(entryOf("Ada Moreau")).queryByText("New this month"),
    ).not.toBeInTheDocument();
  });

  it("keeps the people who spoke on a pressed subject until it is pressed again", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    renderRegister();
    const testing = screen.getByRole("button", { name: /Testing/ });

    // when
    await user.click(testing);

    // then
    expect(testing).toHaveAttribute("aria-pressed", "true");
    expect(entryOf("Ada Moreau")).toBeVisible();
    expect(screen.queryByText("Bo Lind")).not.toBeInTheDocument();
    await user.click(testing);
    expect(entryOf("Bo Lind")).toBeVisible();
  });

  it("steps back whoever never spoke on the subject pointed at", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    renderRegister();

    // when
    await user.hover(screen.getByRole("button", { name: /React/ }));

    // then
    expect(entryOf("Bo Lind")).toHaveClass("opacity-40");
    expect(entryOf("Ada Moreau")).not.toHaveClass("opacity-40");
    await user.hover(entryOf("Ada Moreau"));
    expect(entryOf("Bo Lind")).not.toHaveClass("opacity-40");
  });
});
