import { act, render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Link, MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";

import { noticeStore, notify, notifyError } from "@/components/ui/notice-queue";
import {
  DialogNotice,
  NoticeFrame,
  NoticeLine,
} from "@/components/ui/NoticeLine";

function renderLine() {
  const user = userEvent.setup({ delay: null });
  render(
    <MemoryRouter>
      <NoticeLine />
      <Link to="/elsewhere">Leave</Link>
    </MemoryRouter>,
  );
  return user;
}

const region = (politeness: "assertive" | "polite") =>
  document.querySelector<HTMLElement>(`[aria-live="${politeness}"]`)!;
const line = () => screen.queryByTestId("notice");

describe("NoticeLine", () => {
  afterEach(() => act(() => noticeStore.clear()));

  it("keeps both live regions standing while there is nothing to say", () => {
    // when
    renderLine();

    // then
    expect(region("assertive")).toBeEmptyDOMElement();
    expect(region("polite")).toHaveTextContent("");
    expect(line()).toBeNull();
  });

  it("states a failure as an alert until it is dismissed", async () => {
    // given
    const user = renderLine();
    act(() => notifyError("Could not save."));
    expect(
      within(region("assertive")).getByText("Could not save."),
    ).toBeInTheDocument();

    // when
    await user.click(screen.getByRole("button", { name: "Dismiss" }));

    // then
    expect(line()).toBeNull();
  });

  it("only announces a success that the page shows itself", () => {
    // given
    renderLine();

    // when
    act(() => notify("Saved"));

    // then
    expect(region("polite")).toHaveTextContent("Saved");
    expect(line()).toBeNull();
  });

  it("offers what can be undone, and is gone once it was", async () => {
    // given
    const undo = vi.fn();
    const user = renderLine();
    act(() => notify("Removed", { label: "Undo", onPress: undo }));

    // when
    await user.click(
      within(region("polite")).getByRole("button", { name: "Undo" }),
    );

    // then
    expect(undo).toHaveBeenCalledOnce();
    expect(line()).toBeNull();
  });

  it("keeps a lasting notice beside the next one, and after it", async () => {
    // given
    const user = renderLine();
    const signIn = vi.fn();
    act(() => {
      noticeStore.raise({
        title: "Sign-in is unavailable.",
        tone: "neutral",
        action: { label: "Sign in", onPress: signIn },
        lasting: true,
      });
    });

    // when
    act(() => notifyError("Could not save."));

    // then
    expect(screen.getByText("Sign-in is unavailable.")).toBeInTheDocument();
    await user.click(
      within(region("assertive")).getByRole("button", { name: "Dismiss" }),
    );
    expect(screen.queryByText("Could not save.")).toBeNull();
    expect(screen.getByRole("button", { name: "Sign in" })).toBeInTheDocument();
  });

  it.each([
    ["a failure", () => notifyError("Could not save."), "Could not save."],
    [
      "an undo",
      () => notify("Removed", { label: "Undo", onPress: vi.fn() }),
      "Removed",
    ],
  ])(
    "keeps %s in view when only a reader is told more",
    (_what, raise, title) => {
      // given
      renderLine();
      act(raise);

      // when
      act(() => notify("Saved"));

      // then
      expect(line()).toHaveTextContent(title);
      expect(region("polite")).toHaveTextContent("Saved");
    },
  );

  it.each([
    ["a failure", () => notifyError("Could not save."), "Could not save."],
    ["a success", () => notify("Saved"), "Saved"],
  ])("announces %s again when it happens again", (_what, raise, title) => {
    // given
    renderLine();
    act(raise);
    const first = screen.getByText(title);

    // when
    act(raise);

    // then
    expect(screen.getByText(title)).not.toBe(first);
  });

  it("is left behind with the page it was raised on", async () => {
    // given
    const user = renderLine();
    act(() => notifyError("Could not save."));

    // when
    await user.click(screen.getByRole("link", { name: "Leave" }));

    // then
    expect(line()).toBeNull();
  });
});

describe("DialogNotice", () => {
  afterEach(() => act(() => noticeStore.clear()));

  it("repeats a failure and nothing else", () => {
    // given
    render(<DialogNotice />);

    // when
    act(() => notify("Removed", { label: "Undo", onPress: vi.fn() }));

    // then
    expect(line()).toBeNull();
    act(() => notifyError("Could not save."));
    expect(region("assertive")).toHaveTextContent("Could not save.");
  });
});

describe("NoticeFrame", () => {
  afterEach(() => act(() => noticeStore.clear()));

  it.each([
    ["a page without a line", <p key="page">page</p>],
    ["a page with a line of its own", <NoticeLine key="page" />],
  ])("shows a notice once on %s", (_what, page) => {
    // given
    render(
      <MemoryRouter>
        <NoticeFrame>{page}</NoticeFrame>
      </MemoryRouter>,
    );

    // when
    act(() => notifyError("Could not save."));

    // then
    expect(screen.getByTestId("notice")).toHaveTextContent("Could not save.");
  });
});
