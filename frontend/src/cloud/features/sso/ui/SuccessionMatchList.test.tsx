import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ComponentProps } from "react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { SuccessionLink } from "@/cloud/features/sso/domain/connection-succession";
import {
  goneLink,
  linkPage,
  LONG_ADDRESS,
  successionLink,
} from "@/cloud/features/sso/domain/succession-link.test-helpers";
import { SuccessionMatchList } from "@/cloud/features/sso/ui/SuccessionMatchList";

const { undo, links } = vi.hoisted(() => ({
  undo: vi.fn(),
  links: vi.fn(),
}));

vi.mock("@/cloud/features/sso/api/use-succession", () => ({
  useUndoSuccessionLink: () => ({ mutate: undo, isPending: false }),
  useSuccessionLinks: () => links() as never,
}));

const REWRITTEN = successionLink();

const EXACT = successionLink({
  userId: "8f1c2d3e-0000-4000-8000-000000000002",
  displayName: "Sam Kept",
  matchedAddress: "sam@kept.example",
  currentAddress: "sam@kept.example",
  matchedBy: "EXACT_ADDRESS",
});

const MOVED_TO = "josephine.bloggs-hartley@engineering.example";

/** Named, and moved: the one row that carries a long address on its second line rather than its first. */
const MOVED_LONG = successionLink({
  userId: "8f1c2d3e-0000-4000-8000-000000000004",
  displayName: "Josephine Bloggs-Hartley",
  matchedAddress: LONG_ADDRESS,
  currentAddress: MOVED_TO,
});

const UNDO_REWRITTEN = `Undo ${REWRITTEN.matchedAddress}`;

function pending() {
  links.mockReturnValue({ data: undefined, isPending: true, isError: false });
}

function loaded(content: readonly SuccessionLink[]) {
  links.mockReturnValue({
    data: linkPage(content),
    isPending: false,
    isError: false,
  });
}

function renderList(
  overrides: Partial<ComponentProps<typeof SuccessionMatchList>> = {},
) {
  render(
    <SuccessionMatchList
      connectionId={3}
      canWrite
      matchesPurged={false}
      matchedCount={1}
      {...overrides}
    />,
  );
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  vi.clearAllMocks();
  user = userEvent.setup({ delay: null });
});

describe("SuccessionMatchList", () => {
  it("names the member and both addresses, never the subject", () => {
    loaded([REWRITTEN]);

    renderList();

    expect(screen.getByText("Jane Okafor")).toBeVisible();
    expect(
      screen.getByText(/d\.okafor@acme-legacy\.com.*j\.okafor@acme-group\.com/),
    ).toBeVisible();
    expect(screen.queryByText(/8f1c2d3e-/)).not.toBeInTheDocument();
  });

  // An unresolved subject nulls the name and the current address together. One address is left, it
  // is already the row's headline, and repeating it below would draw an arrow pointing at itself.
  it("falls back to the matched address for a member who is gone", () => {
    loaded([goneLink]);

    renderList();

    expect(screen.getByText(LONG_ADDRESS)).toBeVisible();
    expect(screen.queryByText(/→/)).not.toBeInTheDocument();
  });

  // The address a rewritten member was matched on is the one they held, not the one they arrived
  // with, so the two grounds have to be told apart on the row itself.
  it("says which of the two grounds matched each member", () => {
    loaded([REWRITTEN, EXACT]);

    renderList({ matchedCount: 2 });

    expect(screen.getByText(/rewritten/i)).toBeVisible();
    expect(screen.getByText(/already held/i)).toBeVisible();
    expect(screen.getAllByRole("listitem")).toHaveLength(2);
  });

  // A real address has no space to break at, and the row is a flex column, which floors at its
  // longest unbreakable run: without this the row is wider than the card on a phone. jsdom cannot
  // see the overflow, so the class that prevents it is what is held - on both of the lines an
  // address can land on, since which one it lands on depends on whether the member still has a name.
  it("lets a long address break rather than widen the row", () => {
    loaded([goneLink, MOVED_LONG]);

    renderList({ matchedCount: 2 });

    expect(screen.getByText(LONG_ADDRESS)).toHaveClass("break-words");
    expect(screen.getByText(`${LONG_ADDRESS} → ${MOVED_TO}`)).toHaveClass(
      "break-words",
    );
  });

  // Two members can share a display name; the address is the handle that stays distinct.
  it("names the undo after the address, not the member", async () => {
    loaded([REWRITTEN]);

    renderList();
    await user.click(screen.getByRole("button", { name: UNDO_REWRITTEN }));

    expect(undo).not.toHaveBeenCalled();
    expect(screen.getByRole("alertdialog")).toBeVisible();

    await user.click(screen.getByRole("button", { name: "Undo" }));

    expect(undo.mock.calls[0]?.[0]).toEqual({
      connectionId: 3,
      userId: REWRITTEN.userId,
    });
  });

  // The one thing this dialog must not get wrong. Undo deletes the federated identity on this
  // connection's aliases and nothing else, so while the window is open the same address is matched
  // again on the next sign-in - the link it just cleared was the only thing stopping that. An
  // earlier draft of this sentence promised a new person, which is true only after closing.
  it("says an undo does not hold while the window is still open", async () => {
    loaded([REWRITTEN]);

    renderList();
    await user.click(screen.getByRole("button", { name: UNDO_REWRITTEN }));

    const dialog = within(screen.getByRole("alertdialog"));

    expect(
      dialog.getByText(/the address can match again on the next sign-in/i),
    ).toBeVisible();
    expect(dialog.getByText(/so close the succession first/i)).toBeVisible();
    expect(dialog.queryByText(/makes a new person/i)).not.toBeInTheDocument();
  });

  it("offers no undo to an administrator who cannot write", () => {
    loaded([REWRITTEN]);

    renderList({ canWrite: false });

    expect(
      screen.queryByRole("button", { name: /undo/i }),
    ).not.toBeInTheDocument();
  });

  // Nothing to search and nothing to page: a connection that matched nobody gets neither control.
  it("says plainly when nothing has been matched", () => {
    loaded([]);

    renderList({ matchedCount: 0 });

    expect(screen.getByText(/no member has been matched/i)).toBeVisible();
    expect(screen.queryByRole("searchbox")).not.toBeInTheDocument();
    expect(
      screen.queryByRole("navigation", { name: "Pagination" }),
    ).not.toBeInTheDocument();
  });

  // An empty page and a page that has not answered yet are the same absence of rows, and the
  // difference matters: one says nobody matched, the other says nothing at all yet.
  it("says it is still reading rather than that nobody matched", () => {
    pending();

    renderList({ matchedCount: 412 });

    expect(screen.getByText("Loading…")).toBeVisible();
    expect(screen.queryByText(/no member has been matched/i)).toBeNull();
  });

  // The connection carries the count before the first page answers. Reading the headline off the
  // page alone would paint it blank and then fill it in, one flicker per open.
  it("heads the list off the connection until the first page answers", () => {
    pending();

    renderList({ matchedCount: 412 });

    expect(screen.getByText("Matched members (412)")).toBeVisible();
  });

  it("says so when the matches could not load, offering to try again", () => {
    // given
    links.mockReturnValue({
      data: undefined,
      isPending: false,
      isError: true,
      errorUpdateCount: 1,
      isFetching: false,
      refetch: vi.fn(),
    });

    // when
    renderList();

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load the matched members.",
    );
    expect(screen.getByRole("button", { name: "Try again" })).toBeEnabled();
  });
});
