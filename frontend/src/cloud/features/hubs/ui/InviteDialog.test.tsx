import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import type { Community } from "@/features/community/domain/community";
import { stubClipboard } from "@/test/clipboard";

import { InviteDialog } from "./InviteDialog";

const { useShareLinkMock } = vi.hoisted(() => ({ useShareLinkMock: vi.fn() }));

vi.mock("@/features/admin/api/use-current-organization", () => ({
  useCurrentOrganization: () => ({ data: { kind: "HUB" } }),
}));
vi.mock("../api/use-invites", () => ({ useShareLink: useShareLinkMock }));

const url = `${window.location.origin}/invite/aB3xK9pQ2fZ`;

function renderDialog() {
  render(
    <InviteDialog
      slug="rust-hub"
      community={{ slug: "rust-hub", name: "Rust Hub" } as Community}
      isOpen
      onOpenChange={vi.fn()}
    />,
  );
}

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  useShareLinkMock.mockReturnValue({ code: undefined, error: undefined });
});

afterEach(() => {
  Reflect.deleteProperty(navigator, "share");
});

describe("InviteDialog", () => {
  it("shows a preparing state while the link resolves", () => {
    // given / when
    renderDialog();

    // then
    expect(screen.getByText("Preparing link…")).toBeInTheDocument();
  });

  it("copies the link and says so on the button", async () => {
    // given
    const writeText = vi.fn().mockResolvedValue(undefined);
    stubClipboard({ writeText });
    useShareLinkMock.mockReturnValue({ code: "aB3xK9pQ2fZ", error: undefined });
    renderDialog();

    // when
    await user.click(screen.getByRole("button", { name: "Copy link" }));

    // then
    expect(writeText).toHaveBeenCalledWith(url);
    expect(await screen.findByText("Copied")).toBeInTheDocument();
  });

  it("hands the link to the OS share sheet when supported", async () => {
    // given
    const share = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, "share", {
      value: share,
      configurable: true,
    });
    useShareLinkMock.mockReturnValue({ code: "aB3xK9pQ2fZ", error: undefined });
    renderDialog();

    // when
    await user.click(screen.getByRole("button", { name: /share/i }));

    // then
    expect(share).toHaveBeenCalledWith({
      title: "Rust Hub",
      text: "Join Rust Hub on Axonia",
      url,
    });
  });

  it("hides the share button where the OS has no share sheet", () => {
    // given - navigator.share is absent (cleared in afterEach)
    useShareLinkMock.mockReturnValue({ code: "aB3xK9pQ2fZ", error: undefined });

    // when
    renderDialog();

    // then
    expect(screen.queryByRole("button", { name: /share/i })).toBeNull();
    expect(
      screen.getByRole("button", { name: "Copy link" }),
    ).toBeInTheDocument();
  });

  it("surfaces a link-creation failure", () => {
    // given
    useShareLinkMock.mockReturnValue({
      code: undefined,
      error: "Invite capability required",
    });

    // when
    renderDialog();

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Invite capability required",
    );
  });

  it("prefers a fresh link over a stale error from an earlier attempt", () => {
    // given
    useShareLinkMock.mockReturnValue({
      code: "aB3xK9pQ2fZ",
      error: "Something failed",
    });

    // when
    renderDialog();

    // then
    expect(
      screen.getByRole("button", { name: "Copy link" }),
    ).toBeInTheDocument();
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("drops the old configuration controls", () => {
    // given
    useShareLinkMock.mockReturnValue({ code: "aB3xK9pQ2fZ", error: undefined });

    // when
    renderDialog();

    // then
    expect(screen.queryByRole("button", { name: "Create" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Done" })).toBeNull();
    expect(screen.queryByText(/uses/i)).toBeNull();
  });
});
