import { act, fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

import { ThemeProvider } from "@/theme/ThemeProvider";

import { CompanyCeremony } from "./CompanyCeremony";

const stage = () => document.querySelector("[data-ceremony-stage]");

function prefersReducedMotion(reduced: boolean) {
  vi.spyOn(window, "matchMedia").mockImplementation(
    (query) =>
      ({
        matches: reduced && query.includes("reduced-motion"),
        addEventListener: () => undefined,
        removeEventListener: () => undefined,
      }) as unknown as MediaQueryList,
  );
}

/** jsdom lays nothing out; without a size the stage ends at once. */
function laidOut() {
  vi.spyOn(HTMLElement.prototype, "getBoundingClientRect").mockReturnValue(
    new DOMRect(0, 0, 480, 200),
  );
}

/** The dark of the stage comes in only when the answer is called. */
function darkensOnCall() {
  const animation = { onfinish: null } as Animation;
  HTMLElement.prototype.animate = () => animation;
  return () =>
    act(() => {
      animation.onfinish?.({} as AnimationPlaybackEvent);
    });
}

function open(companyName = "Northwind") {
  render(
    <ThemeProvider>
      <MemoryRouter initialEntries={["/communities/guild-id/company-space"]}>
        <Routes>
          <Route path="/communities" element={<p>the lobby</p>} />
          <Route
            path="*"
            element={
              <CompanyCeremony
                companyName={companyName}
                community={{
                  name: "Platform Guild",
                  hue: "#8b5cf6",
                  badgeUrl: null,
                }}
              />
            }
          />
        </Routes>
      </MemoryRouter>
    </ThemeProvider>,
  );
}

afterEach(() => {
  vi.restoreAllMocks();
  Reflect.deleteProperty(HTMLElement.prototype, "animate");
});

describe("CompanyCeremony", () => {
  it("shows the end state with reduced motion", () => {
    // given
    prefersReducedMotion(true);
    laidOut();

    // when
    open();

    // then
    expect(
      screen.getByRole("heading", { name: "Northwind has a home" }),
    ).toBeVisible();
    expect(screen.getByText("Only invited people can get in.")).toBeVisible();
    expect(screen.getByText("Platform Guild")).toBeVisible();
    expect(stage()).toBeNull();
  });

  it("plays on a stage, which any key ends on the end state", async () => {
    // given
    prefersReducedMotion(false);
    laidOut();
    open();
    await vi.waitFor(() => expect(stage()).not.toBeNull());

    // when
    fireEvent.keyDown(window, { key: "Escape" });

    // then
    expect(stage()).toBeNull();
    expect(screen.getByText("Platform Guild")).toBeVisible();
  });

  it("shows the words of the end only once the stage covers them", () => {
    // given
    prefersReducedMotion(false);
    laidOut();
    const darken = darkensOnCall();
    open();
    const words = screen.getByRole("button", {
      name: "Go inside",
    }).parentElement;
    expect(words).toContainElement(
      screen.getByRole("heading", { name: "Northwind has a home" }),
    );
    expect(words).toHaveClass("opacity-0");

    // when
    darken();

    // then
    expect(words).not.toHaveClass("opacity-0");
  });

  it("says a name that the company and the community share once", () => {
    // given
    prefersReducedMotion(true);

    // when
    open("Platform Guild");

    // then
    expect(screen.getAllByText("Platform Guild")).toHaveLength(1);
  });

  it("puts the focus on the way in and says the outcome", async () => {
    // given
    prefersReducedMotion(true);

    // when
    open();

    // then
    expect(screen.getByRole("button", { name: "Go inside" })).toHaveFocus();
    await vi.waitFor(() =>
      expect(screen.getByRole("status")).toHaveTextContent(
        "Northwind has a home. Only invited people can get in.",
      ),
    );
  });

  it("leads to the lobby", async () => {
    // given
    prefersReducedMotion(true);
    open();

    // when
    await userEvent.click(screen.getByRole("button", { name: "Go inside" }));

    // then
    expect(screen.getByText("the lobby")).toBeVisible();
  });
});
