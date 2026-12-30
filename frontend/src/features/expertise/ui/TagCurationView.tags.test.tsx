import type { DndContextProps } from "@dnd-kit/core";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  actions,
  chip,
  dragWith,
  reads,
  showCuration,
} from "@/test/curation-view";

const dnd = vi.hoisted(() => ({ context: {} as unknown }));
vi.mock("@dnd-kit/core", async (original) => {
  const actual = await original<typeof import("@dnd-kit/core")>();
  return {
    ...actual,
    DndContext: (props: DndContextProps) => {
      dnd.context = props;
      return <actual.DndContext {...props} />;
    },
    DragOverlay: ({ children }: { children?: React.ReactNode }) => (
      <div data-testid="in-hand">{children}</div>
    ),
  };
});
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
const drag = dragWith(() => dnd.context as DndContextProps);

beforeEach(() => {
  user = userEvent.setup({ delay: null });
  vi.clearAllMocks();
  reads();
});

async function pick(...names: (string | RegExp)[]) {
  for (const name of names) await user.click(chip(name));
}

async function choose(menu: string, item: string) {
  await user.click(screen.getByRole("button", { name: menu }));
  await user.click(await screen.findByRole("menuitem", { name: item }));
}

const bar = () => screen.queryByRole("toolbar", { name: "Picked tags" });

describe("TagCurationView picked tags", () => {
  it("offers nothing until a tag is picked, and nothing after clearing", async () => {
    // given
    showCuration();
    expect(bar()).not.toBeInTheDocument();

    // when
    await pick("git");

    // then
    expect(bar()).toHaveTextContent("git");

    // when
    await user.click(screen.getByRole("button", { name: "Clear" }));

    // then
    expect(bar()).not.toBeInTheDocument();
    expect(chip("git")).toBeInTheDocument();
  });

  it("lets a tag go with a second press", async () => {
    // given
    showCuration();
    await pick("git");

    // when
    await user.click(
      screen.getByRole("button", { name: "git", pressed: true }),
    );

    // then
    expect(bar()).not.toBeInTheDocument();
  });

  it("puts all of them in a subject, but for those already there", async () => {
    // given
    showCuration();
    await pick("git", "flink", "kafka");
    expect(bar()).toHaveTextContent("3 tags");

    // when
    await choose("Put in a subject", "Streaming");

    // then
    expect(actions.placeInNamedArea.mock.calls).toEqual([
      [3, "flink"],
      [3, "git"],
    ]);
    expect(bar()).not.toBeInTheDocument();
  });

  it("takes one out of its subject", async () => {
    // given
    showCuration();
    await pick("kafka");

    // when
    await choose("Put in a subject", "No subject");

    // then
    expect(actions.removeFromNamedArea).toHaveBeenCalledExactlyOnceWith(
      "kafka",
    );
  });

  it("starts a subject with them", async () => {
    // given
    showCuration();
    await pick("git", "flink");

    // when
    await choose("Put in a subject", "New subject");
    await user.type(
      await screen.findByRole("textbox", { name: "Name" }),
      "Tools{Enter}",
    );

    // then
    expect(actions.createNamedArea).toHaveBeenCalledExactlyOnceWith("Tools", [
      "flink",
      "git",
    ]);
    expect(bar()).not.toBeInTheDocument();
  });

  it("merges them into the name that is chosen", async () => {
    // given
    showCuration();
    await pick("git", "flink", "kafka");

    // when
    await choose("Merge into one tag", "flink");

    // then
    expect(actions.mergeInto).toHaveBeenCalledExactlyOnceWith(
      ["kafka", "git"],
      "flink",
    );
  });

  it("renames a tag", async () => {
    // given
    showCuration();
    await pick("git");

    // when
    await user.click(screen.getByRole("button", { name: "Rename" }));
    const field = await screen.findByRole("textbox");
    await user.clear(field);
    await user.type(field, "version-control");
    await user.click(screen.getByRole("button", { name: /^Rename/ }));

    // then
    expect(actions.renameTag).toHaveBeenCalledExactlyOnceWith(
      "git",
      "version-control",
    );
  });

  it("deletes a tag once its use is known and the delete confirmed", async () => {
    // given
    showCuration();
    await pick("git");
    await user.click(screen.getByRole("button", { name: "Delete" }));

    // when
    const dialog = await screen.findByRole("alertdialog");
    expect(dialog).toHaveTextContent("3 artifacts");
    await user.click(screen.getByRole("button", { name: /^Delete/ }));

    // then
    expect(actions.deleteTag).toHaveBeenCalledExactlyOnceWith("git");
  });

  it("splits a name off a merged tag, which can be neither renamed nor deleted", async () => {
    // given
    showCuration();
    await pick(/^ddd/);
    expect(
      screen.queryByRole("button", { name: "Rename" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Delete" }),
    ).not.toBeInTheDocument();

    // when
    await choose("Split a name off ddd", "domain-driven");

    // then
    expect(actions.splitOff).toHaveBeenCalledExactlyOnceWith(
      "domain-driven",
      "ddd",
    );
  });
});

describe("TagCurationView dragging", () => {
  it("puts a tag in the subject it is let go over", () => {
    // given
    showCuration();

    // when
    drag.lift("git");

    // then
    expect(screen.getByTestId("in-hand")).toHaveTextContent("git");

    // when
    drag.letGo("git", "subject:4");

    // then
    expect(actions.placeInNamedArea).toHaveBeenCalledExactlyOnceWith(4, "git");
    expect(screen.getByTestId("in-hand")).toBeEmptyDOMElement();
  });

  it("merges a tag into the one it is let go over", () => {
    // given
    showCuration();

    // when
    drag.letGo("git", "tag:kafka");

    // then
    expect(actions.mergeInto).toHaveBeenCalledExactlyOnceWith(["git"], "kafka");
    expect(chip("kafka")).toHaveClass("animate-merge-pulse");
  });

  it("takes every picked tag along with the one that is dragged", async () => {
    // given
    showCuration();
    await pick("git", "flink");

    // when
    drag.lift("git");

    // then
    expect(screen.getByTestId("in-hand")).toHaveTextContent("git2");

    // when
    drag.letGo("git", "subject:4");

    // then
    expect(actions.placeInNamedArea).toHaveBeenCalledTimes(2);
    expect(bar()).not.toBeInTheDocument();
  });

  it("changes nothing over nothing, over its own subject, or when given up", () => {
    // given
    showCuration();

    // when
    drag.letGo("git", null);
    drag.letGo("git", "subject:none");
    drag.letGo("kafka", "subject:3");
    drag.lift("git");
    drag.giveUp("git");

    // then
    expect(actions.placeInNamedArea).not.toHaveBeenCalled();
    expect(actions.removeFromNamedArea).not.toHaveBeenCalled();
    expect(actions.mergeInto).not.toHaveBeenCalled();
    expect(screen.getByTestId("in-hand")).toBeEmptyDOMElement();
  });
});
