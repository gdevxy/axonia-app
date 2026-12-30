import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useCurationVocabulary } from "@/features/expertise/api/use-curation";
import {
  actions,
  chip,
  DELIVERY,
  reads,
  showCuration,
  STREAMING,
} from "@/test/curation-view";

vi.mock("@/features/expertise/api/use-curation", () => ({
  useCurationSuggestions: vi.fn(),
  useCurationVocabulary: vi.fn(),
}));
vi.mock("@/features/expertise/api/use-expertise-map", () => ({
  useExpertiseMap: vi.fn(),
}));
vi.mock("@/features/expertise/api/use-named-areas", () => ({
  useNamedAreas: vi.fn(),
  useNamedAreaActions: vi.fn(),
}));
vi.mock("@/features/expertise/api/use-tag-merge", () => ({
  useTagMerge: vi.fn(),
}));
vi.mock("@/features/expertise/api/use-tag-dismissal", () => ({
  useTagDismissal: vi.fn(),
}));
vi.mock("@/features/expertise/api/use-tag-lifecycle", () => ({
  useTagLifecycle: vi.fn(),
  useTagUsage: vi.fn(),
}));
vi.mock("@/features/strands/api/use-strands", () => ({
  useStrands: () => ({ data: { strands: [{ key: "area:3" }] } }),
}));

const tagsIn = (label: string) =>
  within(screen.getByRole("list", { name: label }))
    .getAllByRole("button")
    .map((tag) => tag.textContent);

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  reads();
});

describe("TagCurationView", () => {
  it("shows every tag once, in its subject or in none", () => {
    // when
    showCuration();

    // then
    expect(screen.getByRole("heading", { level: 1 })).toHaveTextContent(
      "Curation",
    );
    expect(tagsIn("Tags in Streaming")).toEqual([
      "kafka",
      "cobolnot on the map",
    ]);
    expect(tagsIn("Tags in no subject")).toEqual(["flink", "git", "ddd+1"]);
    expect(
      within(screen.getByRole("region", { name: "Delivery" })).getByText(
        "Holds no tags yet.",
      ),
    ).toBeInTheDocument();
  });

  it("names in words what a tag stands for", () => {
    // when
    showCuration();

    // then
    expect(chip("ddd, also domain-driven")).toBeInTheDocument();
    expect(chip("cobol, not on the map")).toBeInTheDocument();
  });

  it("takes no tag for missing from the map before the map is there", () => {
    // given
    reads({ map: null });

    // when
    showCuration();

    // then
    expect(screen.queryByText("not on the map")).not.toBeInTheDocument();
  });

  it("finds a tag among those in no subject", async () => {
    // given
    showCuration();

    // when
    await user.type(screen.getByRole("searchbox"), "driven");

    // then
    expect(tagsIn("Tags in no subject")).toEqual(["ddd+1"]);

    // when
    await user.type(screen.getByRole("searchbox"), "-nothing");

    // then
    expect(screen.getByText("None of them match.")).toBeInTheDocument();
  });

  it("says so when every tag is in a subject", () => {
    // given
    reads({
      namedAreas: [
        { ...STREAMING, tags: ["kafka", "flink", "git", "ddd"] },
        DELIVERY,
      ],
    });

    // when
    showCuration();

    // then
    expect(screen.getByText("Every tag is in a subject.")).toBeInTheDocument();
  });

  it("waits for the tags", () => {
    // given
    vi.mocked(useCurationVocabulary).mockReturnValue({
      data: undefined,
      isError: false,
      isLoading: true,
    } as never);

    // when
    showCuration();

    // then
    expect(screen.getByRole("status", { name: "Loading" })).toBeInTheDocument();
  });

  it("says so when the tags cannot load", () => {
    // given
    vi.mocked(useCurationVocabulary).mockReturnValue({
      data: undefined,
      isError: true,
      errorUpdateCount: 1,
      isFetching: false,
    } as never);

    // when
    showCuration();

    // then
    expect(screen.getByText("Could not load the tags.")).toBeInTheDocument();
    expect(
      screen.queryByRole("status", { name: "Loading" }),
    ).not.toBeInTheDocument();
  });

  it("says so when the community has no tags", () => {
    // given
    reads({ vocabulary: [], namedAreas: [] });

    // when
    showCuration();

    // then
    expect(screen.getByText("No tags yet")).toBeInTheDocument();
  });
});

describe("TagCurationView look-alikes", () => {
  const PAIRS = [
    { tagA: "react-hooks", tagB: "hooks", score: 0.92 },
    { tagA: "k8s", tagB: "kubernetes", score: 0.8 },
  ];

  it("stays silent without one", () => {
    // when
    showCuration();

    // then
    expect(
      screen.queryByRole("region", { name: "Look alike" }),
    ).not.toBeInTheDocument();
  });

  it("shows one pair at a time and how many follow", () => {
    // given
    reads({ suggestions: PAIRS });

    // when
    showCuration();

    // then
    expect(
      screen.getByRole("region", { name: "Look alike" }),
    ).toHaveTextContent(
      "react-hooks and hooks look like the same tag, 1 more to look at",
    );
  });

  it.each([
    ["Keep react-hooks", ["hooks"], "react-hooks"],
    ["Keep hooks", ["react-hooks"], "hooks"],
  ])("merges the other one away: %s", async (name, merged, kept) => {
    // given
    reads({ suggestions: PAIRS });
    showCuration();

    // when
    await user.click(screen.getByRole("button", { name }));

    // then
    expect(actions.mergeInto).toHaveBeenCalledExactlyOnceWith(merged, kept);
  });

  it("keeps both", async () => {
    // given
    reads({ suggestions: PAIRS });
    showCuration();

    // when
    await user.click(screen.getByRole("button", { name: "Keep both" }));

    // then
    expect(actions.dismissPair).toHaveBeenCalledExactlyOnceWith(
      "react-hooks",
      "hooks",
    );
  });
});
