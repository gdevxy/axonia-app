import { fireEvent, render, screen } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { beforeEach, describe, expect, it, vi } from "vitest";

import { BacklogView } from "@/features/events/ui/BacklogView";

const { mockBacklogPanel } = vi.hoisted(() => ({
  mockBacklogPanel: vi.fn(),
}));
vi.mock("@/features/events/ui/BacklogPanel", () => ({
  BacklogPanel: (props: unknown) => {
    mockBacklogPanel(props);
    return <div>backlog-panel</div>;
  },
}));
vi.mock("@/features/events/ui/ScheduledPanel", () => ({
  ScheduledPanel: () => <div>scheduled-panel</div>,
}));
vi.mock("@/features/events/ui/PastTopicsPanel", () => ({
  PastTopicsPanel: () => <div>past-panel</div>,
}));
vi.mock("@/features/events/ui/ProposeTopicForm", () => ({
  ProposeTopicForm: () => <div>propose-form</div>,
}));
vi.mock("@/features/events/ui/ActionItemsTab", () => ({
  ActionItemsTab: () => <div>action-items-tab</div>,
}));
vi.mock("@/features/events/api/use-topics", () => ({
  useProposeTopic: () => ({
    mutate: vi.fn(),
    isPending: false,
    isError: false,
  }),
  useTopicCounts: vi.fn(() => ({
    data: { proposed: 12, scheduled: 3, done: 45 },
  })),
}));
const { mockUseActionItems, mockUseSettledActionItems } = vi.hoisted(() => ({
  mockUseActionItems: vi.fn(() => ({ data: { totalElements: 3 } })),
  mockUseSettledActionItems: vi.fn(() => ({
    items: [],
    total: 7 as number | undefined,
    isLoading: false,
    isError: false,
  })),
}));
vi.mock("@/features/events/api/use-action-items", () => ({
  useActionItems: mockUseActionItems,
  useSettledActionItems: mockUseSettledActionItems,
}));

vi.mock("@/features/events/ui/PlanTopicDialog", () => ({
  PlanTopicDialog: ({ canLeaveOpen }: { canLeaveOpen: boolean }) => (
    <p>{canLeaveOpen ? "plan or leave open" : "plan"}</p>
  ),
}));
const { mockMembership, mockPolicy } = vi.hoisted(() => ({
  mockMembership: vi.fn(),
  mockPolicy: vi.fn(),
}));
vi.mock("@/features/community/api/use-membership", () => ({
  useMyMembership: mockMembership,
}));
vi.mock("@/features/community/api/use-contribution-policy", () => ({
  useContributionPolicy: mockPolicy,
}));

describe("BacklogView", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    mockMembership.mockReturnValue({ data: null });
    mockPolicy.mockReturnValue({ canQueueTopics: false });
  });

  it("opens on what is wanted", () => {
    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });
    expect(screen.getByText("backlog-panel")).toBeInTheDocument();
    expect(screen.queryByText("scheduled-panel")).not.toBeInTheDocument();
  });

  it("switches to Planned, Action items and Past tabs", () => {
    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });

    fireEvent.click(screen.getByRole("radio", { name: /Planned/ }));
    expect(screen.getByText("scheduled-panel")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("radio", { name: /Action items/ }));
    expect(screen.getByText("action-items-tab")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("radio", { name: /Past/ }));
    expect(screen.getByText("past-panel")).toBeInTheDocument();
  });

  it("shows live counts on the tabs", () => {
    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });
    expect(screen.getByRole("radio", { name: /Wanted/ })).toHaveTextContent(
      "12",
    );
    expect(screen.getByRole("radio", { name: /Planned/ })).toHaveTextContent(
      "3",
    );
    expect(screen.getByRole("radio", { name: /Past/ })).toHaveTextContent("52");
  });

  /** The Past tab holds settled action items beside done topics, so a badge counting only the
   *  topics would state a smaller total than the tab shows. */
  it("counts settled action items beside done topics on the Past tab", () => {
    mockUseSettledActionItems.mockReturnValue({
      items: [],
      total: 5,
      isLoading: false,
      isError: false,
    });

    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });

    expect(screen.getByRole("radio", { name: /Past/ })).toHaveTextContent("50");
  });

  it("leaves the Past badge off until both halves of its total have answered", () => {
    mockUseSettledActionItems.mockReturnValue({
      items: [],
      total: undefined,
      isLoading: true,
      isError: false,
    });

    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });

    expect(screen.getByRole("radio", { name: /Past/ })).not.toHaveTextContent(
      "45",
    );
  });

  it("carries a live count on the Action items tab", () => {
    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });
    expect(
      screen.getByRole("radio", { name: /Action items/ }),
    ).toHaveTextContent("3");
  });

  it("opens the full form from any tab", () => {
    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });
    fireEvent.click(screen.getByRole("button", { name: "Offer one" }));
    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(screen.getByText("propose-form")).toBeInTheDocument();
  });

  it("defaults the backlog's kind filter to All (no kind param)", () => {
    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });
    const props = mockBacklogPanel.mock.calls.at(-1)?.[0] as {
      kind?: string;
    };
    expect(props.kind).toBeUndefined();
  });

  it("filters the backlog to Requests when the Requests chip is selected", () => {
    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });

    fireEvent.click(screen.getByRole("button", { name: "Requests" }));

    expect(mockBacklogPanel).toHaveBeenLastCalledWith(
      expect.objectContaining({ kind: "REQUEST" }),
    );
  });

  it.each([
    [null, false, undefined],
    [{ role: "MEMBER" }, false, "plan"],
    [{ role: "MEMBER" }, true, "plan or leave open"],
    [{ role: "ORGANIZER" }, false, "plan or leave open"],
  ])(
    "offers %j with the queueing right %s to plan as %s",
    (membership, canQueueTopics, offered) => {
      // given
      mockMembership.mockReturnValue({ data: membership });
      mockPolicy.mockReturnValue({ canQueueTopics });

      // when
      render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });

      // then
      const props = mockBacklogPanel.mock.calls.at(-1)?.[0] as
        { renderPlan?: (topic: object) => ReactNode } | undefined;
      const { container } = render(<>{props?.renderPlan?.({ id: 1 })}</>);
      expect(container).toHaveTextContent(offered ?? /^$/);
    },
  );

  it("no longer offers an Actions filter on the backlog", () => {
    render(<BacklogView slug="backend-guild" />, { wrapper: MemoryRouter });

    expect(
      screen.queryByRole("button", { name: "Actions" }),
    ).not.toBeInTheDocument();
  });
});
