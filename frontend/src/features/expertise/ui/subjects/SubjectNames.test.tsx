import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { expect, it, vi } from "vitest";

import { SubjectNames } from "@/features/expertise/ui/subjects/SubjectNames";
import { ThemeProvider } from "@/theme/ThemeProvider";

const STRANDS = [
  {
    key: "area:1",
    name: "Testing",
    talks: 4,
    lastAt: new Date().toISOString(),
  },
  { key: "tag:ember", name: "ember", talks: 2, lastAt: "2020-03-01T10:00:00Z" },
];

function renderNames(onPoint = vi.fn()) {
  render(
    <ThemeProvider>
      <MemoryRouter>
        <SubjectNames
          slug="guild"
          strands={STRANDS}
          onPoint={onPoint}
          onRoom={vi.fn()}
        />
      </MemoryRouter>
    </ThemeProvider>,
  );
  return onPoint;
}

it("is a list of links without a picture, each with its talks or its silence", () => {
  // when
  renderNames();

  // then
  expect(screen.getByRole("link", { name: /Testing/ })).toHaveTextContent(
    "4 talks",
  );
  const quiet = screen.getByRole("link", { name: /ember/ });
  expect(quiet).toHaveTextContent("quiet since March 2020");
  expect(quiet).toHaveAttribute(
    "href",
    "/communities/guild/expertise/subjects/tag%3Aember",
  );
});

it("points at the strand of the name that has the focus", async () => {
  // given
  const user = userEvent.setup({ delay: null });
  const onPoint = renderNames();

  // when
  await user.tab();
  await user.tab();

  // then
  expect(onPoint.mock.calls).toEqual([[0], [null], [1]]);
});
