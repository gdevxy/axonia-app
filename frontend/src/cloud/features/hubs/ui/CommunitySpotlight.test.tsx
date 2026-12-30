import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  CommunitySpotlight,
  CreateHeroSpotlight,
  type SpotlightItem,
} from "./CommunitySpotlight";

let user: ReturnType<typeof userEvent.setup>;

function slide(name: string): HTMLElement {
  return screen.getByRole("group", { name });
}

beforeEach(() => {
  user = userEvent.setup({ delay: null });
});

const rust: SpotlightItem = {
  id: "hub-rust",
  address: "rust",
  name: "Rust Practitioners",
  tagline: "For Rustaceans everywhere",
  memberCount: 12,
  badgeUrl: null,
  accentColor: null,
};
const go: SpotlightItem = {
  id: "hub-go",
  address: "go",
  name: "Go Guild",
  tagline: null,
  memberCount: null,
  badgeUrl: null,
  accentColor: null,
};

function spotlight(
  props: Partial<Parameters<typeof CommunitySpotlight>[0]> = {},
) {
  return (
    <MemoryRouter>
      <CommunitySpotlight
        eyebrow="Featured community"
        items={[rust, go]}
        ctaLabel="Join in one click"
        onCta={vi.fn()}
        isCtaPending={false}
        withPreviewLinks
        {...props}
      />
    </MemoryRouter>
  );
}

describe("CommunitySpotlight", () => {
  it("renders the first community's card facts", () => {
    // when
    render(spotlight());

    // then
    const first = within(slide("Rust Practitioners, 1 of 2"));
    expect(
      screen.getByRole("region", { name: "Featured community" }),
    ).toBeInTheDocument();
    expect(first.getByText("Featured community")).toBeInTheDocument();
    expect(
      first.getByRole("heading", { name: "Rust Practitioners" }),
    ).toBeInTheDocument();
    expect(first.getByText("For Rustaceans everywhere")).toBeInTheDocument();
    expect(first.getByText(/12 members/)).toBeInTheDocument();
  });

  it("keeps the member count singular for exactly one member", () => {
    // when
    const solo: SpotlightItem = { ...rust, memberCount: 1 };
    render(spotlight({ items: [solo] }));

    // then
    expect(screen.getByText(/1 member$/)).toBeInTheDocument();
  });

  it("links the name to the public preview when withPreviewLinks", () => {
    // when
    render(spotlight());

    // then
    expect(
      screen.getByRole("link", { name: "Rust Practitioners" }),
    ).toHaveAttribute("href", "/c/rust");
  });

  it("renders the name as plain text without preview links", () => {
    // when
    render(spotlight({ withPreviewLinks: false }));

    // then
    expect(screen.queryByRole("link")).not.toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Rust Practitioners" }),
    ).toBeInTheDocument();
  });

  it("fires the CTA with the featured community's id", async () => {
    // given
    const onCta = vi.fn();
    render(spotlight({ onCta }));

    // when
    await user.click(
      within(slide("Rust Practitioners, 1 of 2")).getByRole("button", {
        name: "Join in one click",
      }),
    );

    // then
    expect(onCta).toHaveBeenCalledWith("hub-rust");
  });

  it("renders the name as plain text when the item has no public address", () => {
    // when
    render(spotlight({ items: [{ ...rust, address: null }] }));

    // then
    expect(screen.queryByRole("link")).not.toBeInTheDocument();
    expect(
      screen.getByRole("heading", { name: "Rust Practitioners" }),
    ).toBeInTheDocument();
  });

  it("switches community when its dot is pressed, hiding an absent member count", async () => {
    // given
    render(spotlight());

    // when
    await user.click(screen.getByRole("button", { name: "Show Go Guild" }));

    // then
    const second = slide("Go Guild, 2 of 2");
    expect(second).not.toHaveAttribute("inert");
    expect(
      within(second).getByRole("heading", { name: "Go Guild" }),
    ).toBeInTheDocument();
    expect(within(second).queryByText(/member/)).not.toBeInTheDocument();
  });

  it("renders no dots for a single community", () => {
    // when
    render(spotlight({ items: [rust] }));

    // then
    expect(
      screen.queryByRole("button", { name: /show|slide|pause/i }),
    ).not.toBeInTheDocument();
  });

  it("renders nothing for an empty list", () => {
    // when
    const { container } = render(spotlight({ items: [] }));

    // then
    expect(container).toBeEmptyDOMElement();
  });
});

describe("CommunitySpotlight cap", () => {
  it("features only the first five communities, in the given order", () => {
    // given
    const many = Array.from({ length: 8 }, (_, i) => ({
      ...rust,
      id: `hub-${i}`,
      name: `Hub ${i}`,
    }));

    // when
    render(spotlight({ items: many }));

    // then
    expect(
      screen.getAllByRole("group").map((g) => g.getAttribute("aria-label")),
    ).toEqual([0, 1, 2, 3, 4].map((i) => `Hub ${i}, ${i + 1} of 5`));
    expect(screen.queryByRole("button", { name: "Show Hub 5" })).toBeNull();
  });
});

describe("CreateHeroSpotlight", () => {
  it("invites creation and fires onCreate", async () => {
    // given
    const onCreate = vi.fn();
    render(<CreateHeroSpotlight onCreate={onCreate} />);

    // when
    await user.click(
      screen.getByRole("button", { name: "Create a community" }),
    );

    // then
    expect(
      screen.getByRole("heading", { name: "Start a community here" }),
    ).toBeInTheDocument();
    expect(onCreate).toHaveBeenCalled();
  });
});
