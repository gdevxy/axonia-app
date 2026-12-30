import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  useAddIntent,
  useRemoveIntent,
} from "@/features/learning/api/use-learning";
import type { LearningPage } from "@/features/learning/domain/learning";
import { WantedList } from "@/features/learning/ui/WantedList";
import { renderInQueryClient } from "@/test/query-client";
import { memberFace, wantedArea } from "@/test/wanted-area";

vi.mock("@/features/learning/api/use-learning", () => ({
  useLearners: vi.fn(),
  useAddIntent: vi.fn(),
  useRemoveIntent: vi.fn(),
}));
const notifyError = vi.hoisted(() => vi.fn());
vi.mock("@/components/ui/notice-queue", async (original) => ({
  ...(await original<object>()),
  notifyError,
}));

const add = vi.fn();
const remove = vi.fn();

function hooks({
  adding,
  removing = [],
}: Readonly<{ adding?: string; removing?: readonly string[] }> = {}) {
  vi.mocked(useAddIntent).mockReturnValue({
    mutate: add,
    isPending: adding !== undefined,
    variables: adding,
  } as never);
  vi.mocked(useRemoveIntent).mockReturnValue({
    mutate: remove,
    isRemoving: (tag: string) => removing.includes(tag),
  } as never);
}

const mine = (...tags: string[]) =>
  tags.map((tag) => ({
    tag,
    declaredAt: "2026-03-02T09:00:00Z",
    open: [],
    openCount: 0,
  }));

function renderList(page: Partial<LearningPage>) {
  return renderInQueryClient(
    <MemoryRouter>
      <WantedList
        slug="platform"
        page={{
          member: true,
          archived: false,
          limit: 10,
          mine: [],
          wanted: [],
          ...page,
        }}
        opened={null}
        onOpen={vi.fn()}
      />
    </MemoryRouter>,
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  hooks();
});

describe("WantedList", () => {
  it("puts an area on the member's list", async () => {
    // given
    renderList({ wanted: [wantedArea("kafka")] });

    // when
    await userEvent.click(
      screen.getByRole("button", { name: "Learn it: kafka" }),
    );

    // then
    expect(add).toHaveBeenCalledWith("kafka", expect.anything());
    expect(remove).not.toHaveBeenCalled();
  });

  it("takes an area off the member's list", async () => {
    // given
    renderList({ mine: mine("kafka"), wanted: [wantedArea("kafka")] });

    // when
    await userEvent.click(
      screen.getByRole("button", { name: "On my list: kafka, take it off" }),
    );

    // then
    expect(remove).toHaveBeenCalledWith("kafka");
    expect(add).not.toHaveBeenCalled();
  });

  it("says why an area could not be added", async () => {
    // given
    add.mockImplementation(
      (_tag: string, { onError }: { onError: (error: Error) => void }) => {
        onError(new Error("boom"));
      },
    );
    renderList({ wanted: [wantedArea("kafka")] });

    // when
    await userEvent.click(
      screen.getByRole("button", { name: "Learn it: kafka" }),
    );

    // then
    expect(notifyError).toHaveBeenCalledWith(expect.any(String));
  });

  it("holds only the areas whose change is in flight", () => {
    // given
    hooks({ adding: "rust", removing: ["kafka"] });

    // when
    renderList({
      mine: mine("kafka"),
      wanted: [wantedArea("kafka"), wantedArea("rust"), wantedArea("go")],
    });

    // then
    expect(
      screen.getByRole("button", { name: /^On my list: kafka/ }),
    ).toBeDisabled();
    expect(
      screen.getByRole("button", { name: "Learn it: rust" }),
    ).toBeDisabled();
    expect(screen.getByRole("button", { name: "Learn it: go" })).toBeEnabled();
  });

  it("at the cap leaves only taking an area off", () => {
    // when
    renderList({
      limit: 1,
      mine: mine("kafka"),
      wanted: [wantedArea("kafka"), wantedArea("rust")],
    });

    // then
    expect(
      screen.getByRole("button", { name: /^On my list: kafka/ }),
    ).toBeEnabled();
    expect(
      screen.getByRole("button", { name: "Learn it: rust" }),
    ).toBeDisabled();
  });

  it("says how many want to learn an area, and counts those without a face", () => {
    // when
    renderList({
      wanted: [
        wantedArea("kafka", {
          learners: 6,
          learnerFaces: ["Ana", "Theo", "Mira", "Ravi"].map(memberFace),
        }),
        wantedArea("rust"),
      ],
    });

    // then
    expect(screen.getByText("6 want to learn kafka")).toBeInTheDocument();
    expect(screen.getByText("+2")).toBeInTheDocument();
    expect(screen.getByText("1 wants to learn rust")).toBeInTheDocument();
  });

  it("leads to whoever takes questions on the area", () => {
    // when
    renderList({
      wanted: [
        wantedArea("c++", {
          canBeAsked: 3,
          openCount: 1,
          open: [memberFace("Ana Reis")],
        }),
        wantedArea("kafka", {
          canBeAsked: 2,
          openCount: 2,
          open: [memberFace("Ana Reis"), memberFace("Theo Lind")],
        }),
      ],
    });

    // then
    expect(
      screen.getByRole("link", { name: "Ana Reis: ask about c++" }),
    ).toHaveAttribute(
      "href",
      "/communities/platform/expertise?term=c%2B%2B&who=open",
    );
    expect(
      screen.getByRole("link", { name: "2 take questions: ask about kafka" }),
    ).toBeInTheDocument();
  });

  it("leads to whoever knows the area where nobody takes questions", () => {
    // when
    renderList({
      wanted: [
        wantedArea("kafka", { canBeAsked: 1 }),
        wantedArea("rust", { canBeAsked: 3 }),
      ],
    });

    // then
    expect(screen.getByRole("link", { name: "1 knows kafka" })).toHaveAttribute(
      "href",
      "/communities/platform/expertise?term=kafka",
    );
    expect(
      screen.getByRole("link", { name: "3 know rust" }),
    ).toBeInTheDocument();
  });

  it("offers to ask for a talk where nobody can be asked", () => {
    // when
    renderList({ wanted: [wantedArea("event storming")] });

    // then
    expect(
      screen.getByRole("link", { name: "Ask for a talk on event storming" }),
    ).toHaveAttribute(
      "href",
      "/communities/platform/backlog?ask=event+storming",
    );
  });
});
