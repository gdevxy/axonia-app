import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, expect, it, vi } from "vitest";

import { AskForATalk } from "@/features/events/ui/AskForATalk";

const { propose } = vi.hoisted(() => ({
  propose: vi.fn(
    (_input: unknown, options: { onSuccess: () => void }): void => {
      options.onSuccess();
    },
  ),
}));
vi.mock("@/features/events/api/use-topics", () => ({
  useProposeTopic: () => ({
    mutate: propose,
    isPending: false,
    isError: false,
  }),
}));
vi.mock("@/features/events/ui/ProposeTopicForm", () => ({
  ProposeTopicForm: ({ initialKind }: { initialKind?: string }) => (
    <p>form for {initialKind}</p>
  ),
}));

function showField(search = "") {
  render(
    <MemoryRouter initialEntries={[`/communities/guild/backlog${search}`]}>
      <AskForATalk slug="guild" />
    </MemoryRouter>,
  );
}

beforeEach(() => {
  propose.mockClear();
});

it("asks for a talk with nothing but its title, and says it is there", async () => {
  // given
  const user = userEvent.setup({ delay: null });
  showField();
  const field = screen.getByRole("textbox", { name: "Talk to ask for" });

  // when
  await user.type(field, "  Reading a flame graph {Enter}");

  // then
  expect(propose).toHaveBeenCalledExactlyOnceWith(
    {
      kind: "REQUEST",
      title: "Reading a flame graph",
      description: "",
      tags: [],
    },
    expect.anything(),
  );
  expect(field).toHaveValue("");
  expect(screen.getByRole("status")).toHaveTextContent(
    "Reading a flame graph is on the list.",
  );
});

it("asks for nothing without a title", async () => {
  // given
  const user = userEvent.setup({ delay: null });
  showField();

  // when
  await user.type(
    screen.getByRole("textbox", { name: "Talk to ask for" }),
    "   {Enter}",
  );

  // then
  expect(propose).not.toHaveBeenCalled();
});

it("opens the full form for an offer", async () => {
  // given
  const user = userEvent.setup({ delay: null });
  showField();

  // when
  await user.click(screen.getByRole("button", { name: "Offer one" }));

  // then
  expect(screen.getByText("form for OFFER")).toBeInTheDocument();
});

it("starts from the subject a link names", () => {
  // when
  showField("?ask=event-storming");

  // then
  expect(screen.getByRole("textbox", { name: "Talk to ask for" })).toHaveValue(
    "event-storming",
  );
});
