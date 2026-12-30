import { act, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { poseFor, viewProjection } from "@/components/nerve/camera";
import { weave } from "@/components/nerve/nerve-data";
import { NerveStore } from "@/components/nerve/nerve-store";
import { COLUMN_STEP } from "@/components/nerve/shaders";
import { StrandLabels } from "@/components/nerve/StrandLabels";
import { NerveContext } from "@/components/nerve/use-nerve";
import { hasFastWebGl2 } from "@/lib/webgl-support";

vi.mock("@/lib/webgl-support", () => ({ hasFastWebGl2: vi.fn() }));

const STRANDS = [
  { name: "Backend Guild", detail: "4 sessions", to: "/communities/backend" },
  { name: "2 more", to: "#communities" },
];
const VIEWPORT = { width: 1440, height: 900 };
const WOVEN = weave(
  {
    strands: ["a", "b"],
    columns: [
      [1, 1],
      [1, 1],
    ],
    now: 1,
  },
  COLUMN_STEP,
);

function frame(store: NerveStore, kind: "whole" | "ring") {
  const pose = poseFor({ kind }, WOVEN, VIEWPORT);
  const matrix = viewProjection(
    [pose.focusX + pose.eyeX, pose.eyeY, pose.eyeZ],
    [pose.focusX, pose.targetY, 0],
    VIEWPORT.width / VIEWPORT.height,
  );
  store.emitFrame({ pose, matrix, viewport: VIEWPORT }, WOVEN);
}

function renderLabels(store: NerveStore, onPoint = vi.fn()) {
  render(
    <MemoryRouter>
      <NerveContext value={store}>
        <StrandLabels label="Communities" strands={STRANDS} onPoint={onPoint} />
      </NerveContext>
    </MemoryRouter>,
  );
  return onPoint;
}

const list = () => screen.getByRole("list", { hidden: true });

beforeEach(() => vi.mocked(hasFastWebGl2).mockReturnValue(true));
afterEach(() => vi.useRealTimers());

describe("StrandLabels", () => {
  it("shows the names once the whole nerve is in view, at places of their own", () => {
    // given
    const store = new NerveStore();
    renderLabels(store);

    // when
    act(() => frame(store, "whole"));

    // then
    expect(list().style.opacity).toBe("1");
    const [first, second] = [...list().children].map((item) =>
      (item as HTMLElement).style.transform.split(", "),
    );
    expect(first?.[0]).toMatch(/^translate\(\d/);
    expect(first?.[0]).toBe(second?.[0]);
    expect(first?.[1]).not.toBe(second?.[1]);
  });

  it("stands where the last frame left the strands when it mounts after it", () => {
    // given - a picture that rests draws no further frame
    const store = new NerveStore();
    act(() => frame(store, "whole"));

    // when
    renderLabels(store);

    // then
    expect(list().style.opacity).toBe("1");
  });

  it("holds the names back while the picture is another one", () => {
    // given
    const store = new NerveStore();
    renderLabels(store);

    // when
    act(() => frame(store, "ring"));

    // then
    expect(list().style.opacity).toBe("0");
  });

  it("takes the names out of reach once the page is scrolled over the picture", () => {
    // given
    const store = new NerveStore();
    renderLabels(store);
    act(() => frame(store, "whole"));

    // when
    store.scrolled(280);

    // then
    expect(list().style.visibility).toBe("hidden");
  });

  it("keeps the whole name for a pointer to read, apart from its sessions", () => {
    // when
    renderLabels(new NerveStore());

    // then
    expect(screen.getByTitle("Backend Guild")).toHaveTextContent(
      /^Backend Guild$/,
    );
  });

  it("says which strand is pointed at, by pointer and by focus", () => {
    // given
    const onPoint = renderLabels(new NerveStore());
    const link = screen.getByRole("link", { name: /Backend/, hidden: true });

    // when
    fireEvent.pointerEnter(link);
    fireEvent.pointerLeave(link);
    fireEvent.focus(link);

    // then
    expect(onPoint.mock.calls).toEqual([[0], [null], [0]]);
  });

  it("becomes a plain row of links when the picture never starts", () => {
    // given
    vi.useFakeTimers();
    renderLabels(new NerveStore());
    expect(list()).toHaveClass("fixed");

    // when
    act(() => {
      vi.advanceTimersByTime(4000);
    });

    // then
    expect(list()).not.toHaveClass("fixed");
    expect(list().style.opacity).toBe("");
    expect(screen.getAllByRole("link")).toHaveLength(2);
  });

  it("keeps the names on their strands once a picture was drawn", () => {
    // given
    vi.useFakeTimers();
    const store = new NerveStore();
    renderLabels(store);
    act(() => frame(store, "whole"));

    // when
    act(() => {
      vi.advanceTimersByTime(60_000);
    });

    // then
    expect(list()).toHaveClass("fixed");
  });

  it("waits for as long as the window is in the background, where nothing is drawn", () => {
    // given
    vi.useFakeTimers();
    const hidden = vi.spyOn(document, "hidden", "get").mockReturnValue(true);
    renderLabels(new NerveStore());

    // when
    act(() => {
      vi.advanceTimersByTime(60_000);
    });

    // then
    expect(list()).toHaveClass("fixed");

    // when
    hidden.mockRestore();
    fireEvent(document, new Event("visibilitychange"));
    act(() => {
      vi.advanceTimersByTime(4000);
    });

    // then
    expect(list()).not.toHaveClass("fixed");
  });

  it("becomes a plain row of links once the picture is gone for good", () => {
    // given
    const store = new NerveStore();
    renderLabels(store);
    act(() => frame(store, "whole"));

    // when
    act(() => store.draws(false));

    // then
    expect(list()).not.toHaveClass("fixed");
    act(() => store.draws(true));
    expect(list()).toHaveClass("fixed");
  });

  it("is a plain row of links where nothing can be drawn", () => {
    // given
    vi.mocked(hasFastWebGl2).mockReturnValue(false);

    // when
    renderLabels(new NerveStore());

    // then
    expect(
      screen.getAllByRole("link").map((link) => link.getAttribute("href")),
    ).toEqual(["/communities/backend", "/#communities"]);
    expect(list()).not.toHaveClass("fixed");
  });
});
