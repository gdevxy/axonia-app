import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  useAddIntent,
  useLearners,
} from "@/features/learning/api/use-learning";
import {
  learners,
  page,
  quietHooks,
  renderPage,
} from "@/test/learning-page-view";
import { wantedArea } from "@/test/wanted-area";

// Split out of LearningPage.test.tsx (300-line ceiling): what the community wants to learn.

vi.mock("@/features/expertise/api/use-expertise-areas", () => ({
  useExpertiseAreas: vi.fn(),
}));
vi.mock("@/features/learning/api/use-learning", () => ({
  useLearningPage: vi.fn(),
  useLearners: vi.fn(),
  useAddIntent: vi.fn(),
  useRemoveIntent: vi.fn(),
}));
beforeEach(() => {
  vi.clearAllMocks();
  quietHooks();
});

describe("LearningPage wanted areas", () => {
  it("keeps the order the server sent", () => {
    // given
    page({ wanted: [wantedArea("observability"), wantedArea("kafka")] });

    // when
    renderPage();

    // then
    expect(
      screen
        .getAllByRole("heading", { level: 2 })
        .map((heading) => heading.textContent),
    ).toEqual(["observability", "kafka"]);
  });

  it("picks the area from the URL and lists its learners with a bridge to who knows it", () => {
    // given
    page({
      wanted: [wantedArea("kubernetes", { learners: 1, canBeAsked: 1 })],
    });
    learners([
      {
        userId: "mk",
        displayName: "Mara Keller",
        avatarUrl: null,
        declaredAt: "2025-11-14T09:00:00Z",
      },
    ]);

    // when
    renderPage("?area=kubernetes");

    // then
    expect(vi.mocked(useLearners)).toHaveBeenCalledWith(
      "platform",
      "kubernetes",
    );
    expect(screen.getByText("Mara Keller")).toBeInTheDocument();
    expect(screen.getByText("Since 14 Nov 2025")).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "See who knows kubernetes" }),
    ).toHaveAttribute(
      "href",
      "/communities/platform/expertise?term=kubernetes",
    );
  });

  it("reads a hand-typed area from the URL in its normal form", () => {
    // given
    page({
      wanted: [wantedArea("kubernetes", { learners: 1, canBeAsked: 1 })],
    });

    // when
    renderPage("?area=Kubernetes");

    // then
    expect(vi.mocked(useLearners)).toHaveBeenCalledWith(
      "platform",
      "kubernetes",
    );
    expect(
      screen.getByRole("heading", { name: "Want to learn kubernetes" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "kubernetes" })).toHaveAttribute(
      "aria-expanded",
      "true",
    );
    expect(
      screen.getByRole("link", { name: "See who knows kubernetes" }),
    ).toHaveAttribute(
      "href",
      "/communities/platform/expertise?term=kubernetes",
    );
  });

  it.each(["?area=", "?area=%21%21"])(
    "takes a blank area in the URL (%s) as no pick",
    (search) => {
      // given
      page({ wanted: [wantedArea("kafka", { learners: 1, canBeAsked: 0 })] });

      // when
      renderPage(search);

      // then
      expect(vi.mocked(useLearners)).not.toHaveBeenCalled();
      expect(
        screen.queryByRole("link", { name: /see who knows/i }),
      ).not.toBeInTheDocument();
      expect(screen.getByRole("button", { name: "kafka" })).toHaveAttribute(
        "aria-expanded",
        "false",
      );
    },
  );

  it("opening an area puts it in the URL, closing it takes it out again", async () => {
    // given
    page({ wanted: [wantedArea("kafka")] });
    renderPage();
    const name = screen.getByRole("button", { name: "kafka" });

    // when
    await userEvent.click(name);

    // then
    expect(screen.getByTestId("location")).toHaveTextContent("?area=kafka");
    expect(screen.getByTestId("location")).toHaveAttribute(
      "data-navigation",
      "REPLACE",
    );

    // when
    await userEvent.click(name);

    // then
    expect(screen.getByTestId("location")).toBeEmptyDOMElement();
    expect(name).toHaveAttribute("aria-expanded", "false");
  });

  it("lets the reader be the first to want the area a link names", async () => {
    // given
    const mutate = vi.fn();
    page({ member: true, wanted: [wantedArea("kafka")] });
    vi.mocked(useAddIntent).mockReturnValue({
      mutate,
      isPending: false,
    } as never);
    renderPage("?area=flink");

    // when
    await userEvent.click(
      screen.getByRole("button", { name: "Learn it: flink" }),
    );

    // then
    expect(mutate.mock.calls[0]?.[0]).toBe("flink");
  });

  it("offers nothing to put on the list to somebody who is no member", () => {
    // given
    page({ member: false, wanted: [wantedArea("kafka")] });

    // when
    renderPage("?area=flink");

    // then
    expect(
      screen.queryByRole("region", { name: "flink" }),
    ).not.toBeInTheDocument();
  });

  it("brings the area a link names into view", () => {
    // given
    const scrolled = vi.fn();
    Element.prototype.scrollIntoView = scrolled;
    page({ wanted: [wantedArea("kafka"), wantedArea("flink")] });

    // when
    renderPage("?area=flink");

    // then
    expect(scrolled.mock.contexts).toEqual([
      screen.getByRole("listitem", { name: "flink" }),
    ]);
  });

  it("says so when nothing is wanted yet", () => {
    // given
    page({ wanted: [] });

    // when
    renderPage();

    // then
    expect(screen.getByText("Nothing wanted yet")).toBeInTheDocument();
  });
});
