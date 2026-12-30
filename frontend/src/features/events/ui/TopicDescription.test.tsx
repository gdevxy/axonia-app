import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";

import { TopicDescription } from "@/features/events/ui/TopicDescription";

/** jsdom lays nothing out, so the height of the text and of its box are dictated. */
function stubTextMetrics(text: number, box: number) {
  vi.spyOn(HTMLElement.prototype, "scrollHeight", "get").mockReturnValue(text);
  vi.spyOn(HTMLElement.prototype, "clientHeight", "get").mockReturnValue(box);
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe("TopicDescription", () => {
  it("offers the rest of a text its two lines cut, however short", async () => {
    // given
    stubTextMetrics(72, 48);
    const user = userEvent.setup({ delay: null });
    render(<TopicDescription text="please" />);

    // when
    await user.click(screen.getByRole("button", { name: "Show more" }));

    // then
    expect(
      screen.getByRole("button", { name: "Show less" }),
    ).toBeInTheDocument();
  });

  it("offers nothing more of a long text that fits", () => {
    // given
    stubTextMetrics(48, 48);

    // when
    render(<TopicDescription text={"x".repeat(200)} />);

    // then
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });

  it("measures again once the text is edited", () => {
    // given
    stubTextMetrics(48, 48);
    const { rerender } = render(<TopicDescription text="please" />);

    // when
    stubTextMetrics(72, 48);
    rerender(<TopicDescription text="please, and with a real trace" />);

    // then
    expect(
      screen.getByRole("button", { name: "Show more" }),
    ).toBeInTheDocument();
  });
});
