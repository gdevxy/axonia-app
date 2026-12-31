import { act, fireEvent, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import type { MapContributions } from "@/features/expertise/domain/expertise";
import { ExpertiseMap } from "@/features/expertise/ui/map/ExpertiseMap";
import { SMALL_MAP } from "@/features/expertise/ui/map/map-fixture";
import { renderInQueryClient } from "@/test/query-client";

let contributions: MapContributions;

vi.mock("@/features/expertise/api/use-map-contributions", () => ({
  useMapContributions: () => ({ data: contributions }),
}));
vi.mock("@/features/expertise/api/use-expertise-search", () => ({
  useExpertiseSearch: () => ({ data: [], isLoading: false, isError: false }),
}));
vi.mock("@/features/expertise/ui/StreamCanvas", () => ({
  StreamCanvas: ({ camera }: { camera: { zoom: number } }) => (
    <div data-testid="stream" data-zoom={camera.zoom} />
  ),
}));

const onSeeWhoKnows = vi.fn();
let user: ReturnType<typeof userEvent.setup>;

const knots = () =>
  screen.getByRole("list", { name: "Subjects and tags on the map" });
const knot = (name: string) => within(knots()).getByRole("button", { name });
const panel = () => screen.getByRole("complementary");
const inPanel = (name: string | RegExp) =>
  within(panel()).getByRole("button", { name });

function show() {
  renderInQueryClient(
    <MemoryRouter>
      <ExpertiseMap
        slug="guild"
        map={SMALL_MAP}
        onSeeWhoKnows={onSeeWhoKnows}
      />
    </MemoryRouter>,
  );
}

describe("ExpertiseMap", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    contributions = { people: [], items: [], truncated: false };
    user = userEvent.setup({ delay: null });
  });

  it("holds every subject and every tag as a button, with what each stands for", () => {
    // when
    show();

    // then
    expect(
      within(knots())
        .getAllByRole("button")
        .map((button) => button.getAttribute("aria-label")),
    ).toStrictEqual([
      "Streaming, subject with 2 tags",
      "Architecture, subject with 1 tag",
      "kafka, 2 people",
      "flink, 1 person, takes questions",
      "outbox, 2 people",
      "git, nobody practises it yet",
    ]);
    expect(screen.getByText("Somebody takes questions")).toBeInTheDocument();
    expect(screen.queryByRole("complementary")).not.toBeInTheDocument();
  });

  it("tells what a picked tag is, and leads on to who knows it", async () => {
    // given
    show();

    // when
    await user.click(knot("flink, 1 person, takes questions"));

    // then
    expect(panel()).toHaveTextContent(
      "1 person practises it, 1 takes questions",
    );
    expect(knot("flink, 1 person, takes questions")).toHaveAttribute(
      "aria-current",
      "true",
    );
    await user.click(inPanel("See who knows flink"));
    expect(onSeeWhoKnows).toHaveBeenCalledWith("flink");
  });

  it("goes from a tag to one known by the same people, and to the subject that holds it", async () => {
    // given
    show();
    await user.click(knot("kafka, 2 people"));

    // when
    await user.click(inPanel("outbox, 1 shared person"));
    await user.click(inPanel("In Architecture"));

    // then
    expect(
      within(panel()).getByRole("link", { name: "Open Architecture" }),
    ).toHaveAttribute("href", expect.stringContaining("/communities/guild/"));
    expect(panel()).toHaveTextContent("1 tag");
  });

  it("closes the panel by its button, by the empty picture, or by the subject once more", async () => {
    // given
    show();
    const subject = within(
      screen.getByRole("list", { name: "Subjects" }),
    ).getByRole("button", { name: "Streaming, subject with 2 tags" });

    for (const close of [
      () => user.click(inPanel("Close")),
      () => user.click(screen.getByTestId("map-picture")),
      () => user.click(subject),
    ]) {
      // when
      await user.click(subject);
      expect(subject).toHaveAttribute("aria-pressed", "true");
      await close();

      // then
      expect(screen.queryByRole("complementary")).not.toBeInTheDocument();
    }
  });

  it("lists what a reading measured, and picks a tag from it", async () => {
    // given
    show();

    // when
    await user.click(screen.getByRole("button", { name: /Show/ }));
    await user.click(screen.getByRole("option", { name: "Recently active" }));

    // then
    expect(
      within(panel()).getByRole("heading", { name: "Recently active" }),
    ).toBeInTheDocument();
    await user.click(inPanel(/^kafka/));
    expect(inPanel("See who knows kafka")).toBeInTheDocument();
  });

  it("answers a term, and forgets it once something is picked", async () => {
    // given
    show();
    const box = screen.getByRole("searchbox", { name: "Find on the map" });

    // when
    await user.type(box, "kafka");

    // then
    expect(await screen.findByText("1 tag")).toHaveAttribute("role", "status");
    expect(panel()).toBeInTheDocument();
    await user.click(knot("git, nobody practises it yet"));
    expect(box).toHaveValue("");
    expect(panel()).toHaveTextContent("Nobody practises it yet");
  });

  it("is one stop for the Tab key, with the arrows leading on", () => {
    // given
    show();
    const all = within(knots()).getAllByRole("button");
    act(() => all[0]!.focus());

    // when
    fireEvent.keyDown(all[0]!, { key: "ArrowLeft" });
    const last = document.activeElement;
    fireEvent.keyDown(last!, { key: "ArrowRight" });
    const first = document.activeElement;
    fireEvent.keyDown(first!, { key: "End" });
    fireEvent.keyDown(document.activeElement!, { key: "Home" });
    fireEvent.keyDown(document.activeElement!, { key: "a" });

    // then
    expect(all.filter(({ tabIndex }) => tabIndex === 0)).toHaveLength(1);
    expect(last).toBe(all.at(-1));
    expect(first).toBe(all[0]);
    expect(all[0]).toHaveFocus();
  });

  it("picks nothing when the press turned the ball instead", () => {
    // given
    show();
    const kafka = knot("kafka, 2 people");

    // when
    fireEvent.pointerDown(kafka, {
      pointerId: 1,
      clientX: 0,
      clientY: 0,
      button: 0,
    });
    fireEvent.pointerMove(kafka, { pointerId: 1, clientX: 60, clientY: 0 });
    fireEvent.pointerUp(kafka, { pointerId: 1, clientX: 60, clientY: 0 });
    fireEvent.click(kafka, { detail: 1 });

    // then
    expect(screen.queryByRole("complementary")).not.toBeInTheDocument();
    fireEvent.click(kafka, { detail: 0 });
    expect(panel()).toBeInTheDocument();
  });

  describe("zoom", () => {
    const zoom = async () =>
      Number((await screen.findByTestId("stream")).dataset["zoom"]);

    beforeEach(async () => {
      show();
      await user.click(screen.getByRole("radio", { name: "Over time" }));
    });

    it("stops at each end of its range", async () => {
      // given
      const closer = screen.getByRole("button", { name: "Zoom in" });
      const further = screen.getByRole("button", { name: "Zoom out" });

      // then
      for (let press = 0; press < 3; press++) await user.click(further);
      expect(further).toBeDisabled();
      for (let press = 0; press < 12; press++) await user.click(closer);
      expect(closer).toBeDisabled();
      expect(await zoom()).toBe(8);
    });

    it("follows the wheel, and keeps the page still while it does", async () => {
      // given
      const wheel = (deltaY: number) =>
        fireEvent.wheel(screen.getByTestId("map-picture"), { deltaY });

      // when
      const scrolls = wheel(-120);

      // then
      expect(scrolls).toBe(false);
      expect(await zoom()).toBeGreaterThan(1);
      wheel(120);
      wheel(120);
      expect(await zoom()).toBeLessThan(1);
    });

    it("starts over with another picture", async () => {
      // given
      await user.click(screen.getByRole("button", { name: "Zoom in" }));

      // when
      await user.click(screen.getByRole("radio", { name: "Flat" }));
      await user.click(screen.getByRole("radio", { name: "Over time" }));

      // then
      expect(await zoom()).toBe(1);
    });
  });

  it("says so when Over time shows only the latest", async () => {
    // given
    contributions = { people: [], items: [], truncated: true };
    show();

    // when
    await user.click(screen.getByRole("radio", { name: "Over time" }));

    // then
    expect(
      screen.getByText("Showing the most recent 5,000 contributions"),
    ).toBeInTheDocument();
  });
});
