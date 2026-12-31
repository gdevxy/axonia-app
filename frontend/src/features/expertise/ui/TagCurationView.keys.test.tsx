import { act, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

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

let user: ReturnType<typeof userEvent.setup>;

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  reads();
});

const bar = () => screen.queryByRole("toolbar", { name: "Picked tags" });
const board = () => screen.getAllByRole("status")[0];

describe("TagCurationView from the keyboard", () => {
  it("leads from a picked tag to its actions, and back to the tag once it moved", async () => {
    // given
    showCuration();
    act(() => chip("git").focus());

    // when
    await user.keyboard("{Enter}a");

    // then
    expect(screen.getByText("git picked")).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "Put in a subject" }),
    ).toHaveFocus();

    // when
    actions.placeInNamedArea.mockImplementation(() =>
      reads({
        namedAreas: [STREAMING, { ...DELIVERY, tags: ["git"] }],
      }),
    );
    await user.keyboard("{Enter}");
    await user.click(await screen.findByRole("menuitem", { name: "Delivery" }));

    // then
    expect(actions.placeInNamedArea).toHaveBeenCalledWith(4, "git");
    expect(board()).toHaveTextContent("git is in Delivery");
    await waitFor(() => expect(chip("git")).toHaveFocus());
  });

  it("lets go of what is picked on Escape and stays on the tag", async () => {
    // given
    showCuration();
    act(() => chip("git").focus());
    await user.keyboard("{Enter}a");

    // when
    await user.keyboard("{Escape}");

    // then
    expect(bar()).not.toBeInTheDocument();
    await waitFor(() => expect(chip("git")).toHaveFocus());
  });

  it("offers a merge only into the tag that already stands for others", async () => {
    // given
    showCuration();
    await user.click(chip("git"));
    await user.click(chip(/^ddd/));

    // when
    await user.click(
      screen.getByRole("button", { name: "Merge into one tag" }),
    );

    // then
    expect(
      (await screen.findAllByRole("menuitem")).map((item) => item.textContent),
    ).toEqual(["ddd"]);
  });

  it("says why when two merged tags are picked, and when two of them look alike", async () => {
    // given
    reads({
      vocabulary: [
        { canonicalTag: "ddd", variants: ["domain-driven"], peopleCount: 5 },
        { canonicalTag: "iac", variants: ["infra"], peopleCount: 2 },
      ],
      suggestions: [{ tagA: "ddd", tagB: "iac", score: 0.8 }],
    });
    showCuration();

    // when
    await user.click(chip(/^ddd/));
    await user.click(chip(/^iac/));

    // then
    expect(bar()).toHaveTextContent("Split the merged ones first");
    expect(screen.queryByRole("button", { name: "Keep ddd" })).toBeNull();
    expect(screen.getByText(/Both stand for other names/)).toBeInTheDocument();
  });
});
