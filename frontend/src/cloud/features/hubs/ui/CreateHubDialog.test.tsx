import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { pendingCeremony } from "@/features/community/api/ceremony-handoff";
import { preloadHeroCeremony } from "@/features/community/ui/ceremony/lazy-ceremonies";
import { ApiError } from "@/lib/api-client";

import { CreateHubDialog } from "./CreateHubDialog";

const { createMutate, signinRedirect, enterOrganization } = vi.hoisted(() => ({
  createMutate: vi.fn(),
  signinRedirect: vi.fn(),
  enterOrganization: vi.fn(),
}));

vi.mock("@/auth/session", () => ({ useAuth: () => ({ signinRedirect }) }));
vi.mock("../api/use-create-hub", () => ({
  useCreateHub: () => ({ mutate: createMutate, isPending: false }),
}));
vi.mock("@/auth/enter-organization", () => ({ enterOrganization }));
vi.mock("@/features/community/ui/ceremony/lazy-ceremonies", () => ({
  preloadHeroCeremony: vi.fn(),
}));

const hub = {
  id: "rust-practitioners",
  address: "rust-practitioners",
  name: "Rust Practitioners",
  visibility: "PUBLIC" as const,
  tagline: null,
  memberCount: 1,
};

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
});

describe("CreateHubDialog", () => {
  it("loads the birth ceremony ahead, so it starts at once in the new hub", () => {
    // when
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);

    // then
    expect(preloadHeroCeremony).toHaveBeenCalled();
  });

  it("titles the dialog Create a community", () => {
    // given / when
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);

    // then
    expect(
      screen.getByRole("heading", { name: "Create a community" }),
    ).toBeInTheDocument();
    expect(
      screen.getByPlaceholderText("Shown on the card (optional)"),
    ).toBeInTheDocument();
  });

  it("shows a live slug preview as the name is typed", async () => {
    // given
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);

    // when
    await user.type(screen.getByLabelText(/name/i), "Rust Practitioners");

    // then
    expect(
      screen.getByText("axonia.dev/c/rust-practitioners"),
    ).toBeInTheDocument();
  });

  it("disables Create while the name is empty", () => {
    // given
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);

    // then
    expect(screen.getByRole("button", { name: /create/i })).toBeDisabled();
  });

  it("submits name, tagline and visibility", async () => {
    // given
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);
    await user.type(screen.getByLabelText(/name/i), "Rust Practitioners");
    await user.type(
      screen.getByLabelText(/tagline/i),
      "For Rustaceans everywhere",
    );

    // when
    await user.click(screen.getByRole("button", { name: /create/i }));

    // then
    expect(createMutate).toHaveBeenCalledWith(
      {
        name: "Rust Practitioners",
        tagline: "For Rustaceans everywhere",
        visibility: "PUBLIC",
      },
      expect.any(Object),
    );
  });

  it("enters the hub on success", async () => {
    // given
    createMutate.mockImplementation(
      (
        _body: unknown,
        { onSuccess }: { onSuccess: (h: typeof hub) => void },
      ) => {
        onSuccess(hub);
      },
    );
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);
    await user.type(screen.getByLabelText(/name/i), "Rust Practitioners");

    // when
    await user.click(screen.getByRole("button", { name: /create/i }));

    // then
    expect(enterOrganization).toHaveBeenCalledWith(
      { signinRedirect },
      "rust-practitioners",
    );
    expect(pendingCeremony("rust-practitioners")).toBe("birth");
  });

  it("surfaces a 409 conflict message", async () => {
    // given
    createMutate.mockImplementation(
      (_body: unknown, { onError }: { onError: (e: Error) => void }) => {
        onError(
          new ApiError(
            409,
            "A community with the address 'backend-guild' already exists. Try 'backend-guild-2'.",
          ),
        );
      },
    );
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);
    await user.type(screen.getByLabelText(/name/i), "Rust Practitioners");

    // when
    await user.click(screen.getByRole("button", { name: /create/i }));

    // then
    expect(
      screen.getByText(
        "A community with the address 'backend-guild' already exists. Try 'backend-guild-2'.",
      ),
    ).toBeInTheDocument();
  });

  it("shows the public address preview only when Public is selected", async () => {
    // given
    render(<CreateHubDialog isOpen onOpenChange={() => {}} />);

    // when
    await user.type(screen.getByLabelText("Name"), "Backend Guild");

    // then
    expect(screen.getByText("axonia.dev/c/backend-guild")).toBeInTheDocument();

    // when: switch to Private
    await user.click(screen.getByRole("radio", { name: /Private/i }));

    // then: address preview disappears
    expect(screen.queryByText(/axonia\.dev\/c\//)).not.toBeInTheDocument();
  });
});
