import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

import { NerveStore } from "@/components/nerve/nerve-store";
import { NerveContext } from "@/components/nerve/use-nerve";
import { PreviewFrame, PreviewTitle } from "@/components/patterns/PreviewFrame";

vi.mock("@/components/patterns/ThemeToggle", () => ({
  ThemeToggle: () => <button type="button">theme</button>,
}));

describe("PreviewFrame", () => {
  it("sets one page's words beside the ring", () => {
    // given
    const store = new NerveStore();

    // when
    render(
      <NerveContext value={store}>
        <PreviewFrame>
          <PreviewTitle>Session ended</PreviewTitle>
        </PreviewFrame>
      </NerveContext>,
    );

    // then
    expect(screen.getByRole("main")).toContainElement(
      screen.getByRole("heading", { level: 1, name: "Session ended" }),
    );
    expect(screen.getByRole("button", { name: "theme" })).toBeVisible();
    expect(store.scene()?.view).toEqual({ kind: "ring" });
  });
});
