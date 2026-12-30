import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { actions, reads, showCuration, STREAMING } from "@/test/curation-view";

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

const press = (name: string) =>
  user.click(screen.getByRole("button", { name }));
const nameField = () => screen.getByRole("textbox", { name: "Name" });

describe("TagCurationView subjects", () => {
  it("creates an empty one from a typed name, on Enter as well", async () => {
    // given
    showCuration();
    await press("New subject");

    // when
    await user.type(nameField(), " Platform {Enter}");

    // then
    expect(actions.createNamedArea).toHaveBeenCalledExactlyOnceWith(
      "Platform",
      [],
    );
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
  });

  it("refuses a blank name and one longer than 80 characters", async () => {
    // given
    showCuration();
    await press("New subject");

    // when
    await user.type(nameField(), "   {Enter}");
    await user.type(nameField(), "a".repeat(81));

    // then
    expect(
      screen.getByText("A name can be at most 80 characters."),
    ).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Create" })).toBeDisabled();
    expect(actions.createNamedArea).not.toHaveBeenCalled();
  });

  it("creates nothing when cancelled", async () => {
    // given
    showCuration();
    await press("New subject");

    // when
    await press("Cancel");

    // then
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(actions.createNamedArea).not.toHaveBeenCalled();
  });

  it("renames one, starting from its current name", async () => {
    // given
    showCuration();
    await press("Rename Streaming");
    expect(nameField()).toHaveValue("Streaming");

    // when
    await user.clear(nameField());
    await user.type(nameField(), "Events");
    await press("Rename");

    // then
    expect(actions.renameNamedArea).toHaveBeenCalledExactlyOnceWith(
      3,
      "Events",
    );
  });

  it("deletes one once confirmed, and says its tags stay", async () => {
    // given
    showCuration();
    await press("Delete Streaming");
    expect(screen.getByText("Its tags stay, in no subject.")).toBeVisible();

    // when
    await press("Delete");

    // then
    expect(actions.deleteNamedArea).toHaveBeenCalledExactlyOnceWith(STREAMING);
  });

  it("starts the first one from tags used together", async () => {
    // given
    const tags = ["kafka", "flink", ..."abcdefghijkl"];
    reads({
      namedAreas: [],
      map: {
        topics: tags.map((canonicalTag, index) => ({
          canonicalTag,
          practitionerCount: index === 0 ? 9 : 1,
          signalCount: index === 0 ? 9 : 1,
        })),
        links: [
          { a: "kafka", b: "flink", weight: 5 },
          { a: "kafka", b: "a", weight: 5 },
        ],
      },
    });
    showCuration();

    expect(
      screen.getAllByRole("button", { name: /^Start around/ }),
    ).toHaveLength(1);

    // when
    await user.click(
      screen.getByRole("button", { name: "Start around kafka" }),
    );

    // then
    expect(screen.getByText(/^Holds .*kafka/)).toBeInTheDocument();

    // when
    await user.type(nameField(), "Streaming{Enter}");

    // then
    expect(actions.createNamedArea).toHaveBeenCalledExactlyOnceWith(
      "Streaming",
      expect.arrayContaining(["kafka", "flink"]),
    );
  });

  it("offers no start before the map is there", () => {
    // given
    reads({ namedAreas: [], map: null });

    // when
    showCuration();

    // then
    expect(screen.getByText("No subjects yet")).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: /^Start around/ }),
    ).not.toBeInTheDocument();
  });
});
