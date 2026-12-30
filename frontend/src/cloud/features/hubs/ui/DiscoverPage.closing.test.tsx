import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useMyOrganizations } from "@/features/admin/api/use-my-organizations";

import { useHubDirectory } from "../api/use-hub-directory";
import { DiscoverPage } from "./DiscoverPage";

vi.mock("@/auth/session", () => ({ useAuth: () => ({}) }));
vi.mock("@/features/admin/api/use-my-organizations", () => ({
  useMyOrganizations: vi.fn(),
}));
vi.mock("../api/use-hub-directory", () => ({ useHubDirectory: vi.fn() }));
vi.mock("../api/use-join-hub", () => ({
  useJoinHub: () => ({ mutate: vi.fn(), isPending: false }),
}));
vi.mock("./LobbyTopbar", () => ({ LobbyTopbar: () => null }));
vi.mock("./CreateHubDialog", () => ({
  CreateHubDialog: ({
    isOpen,
    onOpenChange,
  }: {
    isOpen: boolean;
    onOpenChange: (isOpen: boolean) => void;
  }) =>
    isOpen && (
      <button type="button" onClick={() => onOpenChange(false)}>
        creating
      </button>
    ),
}));

function directoryIs(
  state: Readonly<{ data?: unknown[]; isPending: boolean }>,
) {
  vi.mocked(useHubDirectory).mockReturnValue({
    ...state,
    isError: false,
  } as never);
}

function belongsTo(...ids: string[]) {
  vi.mocked(useMyOrganizations).mockReturnValue({
    data: ids.map((id) => ({ id, name: id })),
  } as never);
}

function renderPage(address = "/discover") {
  render(
    <MemoryRouter initialEntries={[address]}>
      <DiscoverPage />
    </MemoryRouter>,
  );
}

const card = () => screen.queryByRole("link", { name: "Buy me a coffee" });

describe("the end of the Discover page", () => {
  beforeEach(() => {
    directoryIs({ data: [], isPending: false });
    belongsTo("lodge");
  });

  it("offers a member the next coffee", () => {
    renderPage();
    expect(card()).toBeInTheDocument();
  });

  it("asks a newcomer for nothing", () => {
    belongsTo();
    renderPage();
    expect(card()).not.toBeInTheDocument();
  });

  it("waits for the directory above it", () => {
    directoryIs({ isPending: true });
    renderPage();
    expect(card()).not.toBeInTheDocument();
  });

  it("stays out of a search", async () => {
    renderPage();
    await userEvent.type(screen.getByRole("searchbox"), "rust");
    expect(card()).not.toBeInTheDocument();
  });
});

describe("arriving from the front door to start a guild", () => {
  it("opens the dialog at once, and only once", async () => {
    // given
    const user = userEvent.setup({ delay: null });
    directoryIs({ data: [], isPending: false });
    belongsTo();
    renderPage("/discover?start=guild");

    // when
    await user.click(screen.getByRole("button", { name: "creating" }));

    // then
    expect(screen.queryByText("creating")).not.toBeInTheDocument();
  });
});
