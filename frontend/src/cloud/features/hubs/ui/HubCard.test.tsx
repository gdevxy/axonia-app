import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { PublicHubSummary } from "../domain/hub";
import { HubCard } from "./HubCard";

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

const hub: PublicHubSummary = {
  id: "hub-1",
  address: "rust",
  name: "Rust Practitioners",
  tagline: "For Rustaceans everywhere",
  memberCount: 12,
  badgeUrl: null,
  accentColor: null,
};

function card(props: Partial<Parameters<typeof HubCard>[0]> = {}) {
  return (
    <MemoryRouter>
      <HubCard
        hub={hub}
        joined={false}
        onJoin={vi.fn()}
        onOpen={vi.fn()}
        isJoining={false}
        {...props}
      />
    </MemoryRouter>
  );
}

describe("HubCard", () => {
  it("renders the hub's name, tagline and member count", () => {
    // when
    render(card());

    // then
    expect(
      screen.getByRole("link", { name: "Rust Practitioners" }),
    ).toHaveAttribute("href", "/c/rust");
    expect(screen.getByText("For Rustaceans everywhere")).toBeInTheDocument();
    expect(screen.getByText("12 members")).toBeInTheDocument();
  });

  it("fires onJoin with the hub's id when Join is clicked", async () => {
    // given
    const onJoin = vi.fn();
    render(card({ onJoin }));

    // when
    await user.click(screen.getByRole("button", { name: /join/i }));

    // then
    expect(onJoin).toHaveBeenCalledWith("hub-1");
  });

  it("shows the joined check state and no Join button when already joined", () => {
    // when
    render(card({ joined: true }));

    // then
    expect(screen.getByText(/joined/i)).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: /join/i }),
    ).not.toBeInTheDocument();
  });

  it("opens the community via the name when already joined, instead of linking to the preview", async () => {
    // given
    const onOpen = vi.fn();
    render(card({ joined: true, onOpen }));

    // when
    await user.click(
      screen.getByRole("button", { name: "Rust Practitioners" }),
    );

    // then
    expect(onOpen).toHaveBeenCalledWith("hub-1");
    expect(
      screen.queryByRole("link", { name: "Rust Practitioners" }),
    ).not.toBeInTheDocument();
  });

  it("renders the name as plain text when the hub has no public address", () => {
    // when
    render(card({ hub: { ...hub, address: null } }));

    // then
    expect(screen.getByText("Rust Practitioners")).toBeInTheDocument();
    expect(
      screen.queryByRole("link", { name: "Rust Practitioners" }),
    ).not.toBeInTheDocument();
  });

  it("shows the community badge when set", () => {
    render(card({ hub: { ...hub, badgeUrl: "https://cdn/badge.png" } }));
    expect(
      screen.getByRole("img", { name: "Rust Practitioners" }),
    ).toHaveAttribute("src", "https://cdn/badge.png");
  });

  it("falls back to accent-tinted initials without a badge", () => {
    render(card({ hub: { ...hub, accentColor: "#1aa6a0" } }));
    expect(screen.getByText("RP")).toBeInTheDocument();
  });
});
