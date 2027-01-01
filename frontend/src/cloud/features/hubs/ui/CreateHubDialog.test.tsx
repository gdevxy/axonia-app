import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { preloadHeroCeremony } from "@/features/community/ui/ceremony/lazy-ceremonies";
import { ApiError } from "@/lib/api-client";

import { CreateHubDialog } from "./CreateHubDialog";

const { creating, opening } = vi.hoisted(() => {
  const mutation = () => ({
    mutate: vi.fn(),
    reset: vi.fn(),
    isPending: false,
    isSuccess: false,
    isError: false,
    error: null as Error | null,
  });
  return { creating: mutation(), opening: mutation() };
});

vi.mock("../api/use-create-hub", () => ({ useCreateHub: () => creating }));
vi.mock("@/cloud/features/companies/api/use-company-mutations", () => ({
  useOpenCompany: () => opening,
}));
vi.mock("@/features/community/ui/ceremony/lazy-ceremonies", () => ({
  preloadHeroCeremony: vi.fn(),
}));

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  Object.assign(creating, { isError: false, error: null });
});

describe("CreateHubDialog", () => {
  it("loads the birth ceremony ahead, so it starts at once in the new hub", () => {
    // when
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);

    // then
    expect(preloadHeroCeremony).toHaveBeenCalled();
  });

  it("asks who it is for, everyone first", () => {
    // given / when
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);

    // then
    expect(
      screen.getByRole("heading", { name: "Start something" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("radiogroup", { name: "Who is it for?" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("radio", { name: /Everyone/ })).toBeChecked();
    expect(
      screen.getByText("axonia.dev/c/rust-practitioners"),
    ).toBeInTheDocument();
    expect(
      screen.getByPlaceholderText("Shown on the card (optional)"),
    ).toBeInTheDocument();
  });

  it("shows a live slug preview as the name is typed", async () => {
    // given
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);

    // when
    await user.type(screen.getByLabelText("Name"), "Rust Practitioners");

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
    await user.type(screen.getByLabelText("Name"), "Rust Practitioners");
    await user.type(
      screen.getByLabelText(/tagline/i),
      "For Rustaceans everywhere",
    );

    // when
    await user.click(screen.getByRole("button", { name: /create/i }));

    // then
    expect(creating.mutate.mock.lastCall?.[0]).toEqual({
      name: "Rust Practitioners",
      tagline: "For Rustaceans everywhere",
      visibility: "PUBLIC",
    });
  });

  it("surfaces a 409 conflict message", () => {
    // given
    Object.assign(creating, {
      isError: true,
      error: new ApiError(
        409,
        "A community with the address 'backend-guild' already exists. Try 'backend-guild-2'.",
      ),
    });

    // when
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);

    // then
    expect(
      screen.getByText(
        "A community with the address 'backend-guild' already exists. Try 'backend-guild-2'.",
      ),
    ).toBeInTheDocument();
  });

  it("shows the public address preview only for everyone", async () => {
    // given
    render(<CreateHubDialog isOpen onOpenChange={() => {}} />);

    // when
    await user.type(screen.getByLabelText("Name"), "Backend Guild");

    // then
    expect(screen.getByText("axonia.dev/c/backend-guild")).toBeInTheDocument();

    // when: switch to a private group
    await user.click(screen.getByRole("radio", { name: /A private group/ }));

    // then: address preview disappears
    expect(screen.queryByText(/axonia\.dev\/c\//)).not.toBeInTheDocument();
  });
});

describe("CreateHubDialog for a company", () => {
  async function chooseCompany() {
    render(<CreateHubDialog isOpen onOpenChange={vi.fn()} />);
    await user.click(screen.getByRole("radio", { name: /A company/ }));
  }

  it("asks a company for its first community", async () => {
    // given
    await chooseCompany();
    await user.type(screen.getByLabelText("Company"), " Northwind ");
    expect(screen.getByRole("button", { name: "Create" })).toBeDisabled();

    // when
    await user.type(screen.getByLabelText("First community"), "Platform Guild");
    await user.click(screen.getByRole("button", { name: "Create" }));

    // then
    expect(screen.queryByLabelText("Tagline")).not.toBeInTheDocument();
    expect(opening.mutate.mock.lastCall?.[0]).toEqual({
      name: "Northwind",
      communityName: "Platform Guild",
    });
  });
});
