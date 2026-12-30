import { screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { useLearningPage } from "@/features/learning/api/use-learning";
import type { HeldArea } from "@/features/learning/domain/learning";
import { page, quietHooks, renderPage } from "@/test/learning-page-view";
import { wantedArea } from "@/test/wanted-area";

vi.mock("@/features/expertise/api/use-expertise-areas", () => ({
  useExpertiseAreas: vi.fn(),
}));
vi.mock("@/features/learning/api/use-learning", () => ({
  useLearningPage: vi.fn(),
  useLearners: vi.fn(),
  useAddIntent: vi.fn(),
  useRemoveIntent: vi.fn(),
}));
function held(tag: string): HeldArea {
  return {
    tag,
    declaredAt: "2026-03-02T09:00:00Z",
    open: [],
    openCount: 0,
  };
}

function tenAreas(): HeldArea[] {
  return Array.from({ length: 10 }, (_, at) => held(`area-${at}`));
}

beforeEach(() => {
  vi.clearAllMocks();
  quietHooks();
});

describe("LearningPage", () => {
  it("counts the member's areas against the cap", () => {
    // given
    page({ member: true, mine: [held("kubernetes")] });

    // when
    renderPage();

    // then
    expect(screen.getByText("1 of 10 on my list")).toBeInTheDocument();
    expect(
      screen.getByRole("combobox", { name: "Add an area to learn" }),
    ).toBeInTheDocument();
  });

  it("hides the add field at the cap", () => {
    // given
    page({ member: true, mine: tenAreas() });

    // when
    renderPage();

    // then
    expect(
      screen.queryByRole("combobox", { name: "Add an area to learn" }),
    ).not.toBeInTheDocument();
  });

  it("shows no list and no add field of their own to a non-member", () => {
    // given
    page({ member: false, wanted: [wantedArea("kafka")] });

    // when
    renderPage();

    // then
    expect(screen.queryByText(/on my list/i)).not.toBeInTheDocument();
    expect(
      screen.queryByRole("combobox", { name: "Add an area to learn" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Learn it: kafka" }),
    ).not.toBeInTheDocument();
  });

  it("keeps removal but not adding in an archived community", () => {
    // given
    page({
      member: true,
      archived: true,
      mine: [held("kafka")],
      wanted: [wantedArea("kafka"), wantedArea("rust")],
    });

    // when
    renderPage();

    // then
    expect(
      screen.queryByRole("combobox", { name: "Add an area to learn" }),
    ).not.toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "On my list: kafka, take it off" }),
    ).toBeEnabled();
    expect(
      screen.queryByRole("button", { name: "Learn it: rust" }),
    ).not.toBeInTheDocument();
  });

  it("says so while the page loads", () => {
    // given
    vi.mocked(useLearningPage).mockReturnValue({
      isLoading: true,
      isError: false,
      data: undefined,
    } as never);

    // when
    renderPage();

    // then
    expect(screen.getByRole("status", { name: "Loading" })).toBeInTheDocument();
  });

  it("says so when the page cannot load", () => {
    // given
    vi.mocked(useLearningPage).mockReturnValue({
      isLoading: false,
      isError: true,
      data: undefined,
    } as never);

    // when
    renderPage();

    // then
    expect(screen.getByRole("alert")).toHaveTextContent(
      "Could not load learning.",
    );
  });
});
